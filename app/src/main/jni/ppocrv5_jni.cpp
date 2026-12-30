#include <android/asset_manager_jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <jni.h>

#include <algorithm>
#include <cmath>
#include <string>
#include <vector>

#include <opencv2/core/core.hpp>
#include <opencv2/imgproc/imgproc.hpp>
#include <platform.h>

#include "ppocrv5.h"

static PPOCRv5Engine* g_engine = nullptr;
static ncnn::Mutex g_mutex;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_changakira_daylit_util_PpOcrV5Native_nativeInit(
    JNIEnv* env,
    jobject /* thiz */,
    jobject assetManager
)
{
    if (!assetManager) return JNI_FALSE;
    AAssetManager* mgr = AAssetManager_fromJava(env, assetManager);
    if (!mgr) return JNI_FALSE;

    ncnn::MutexLockGuard guard(g_mutex);
    if (g_engine != nullptr)
    {
        return JNI_TRUE;
    }

    auto* engine = new PPOCRv5Engine();
    int ret = engine->load(
        mgr,
        "ppocrv5/PP_OCRv5_mobile_det.ncnn.param",
        "ppocrv5/PP_OCRv5_mobile_det.ncnn.bin",
        "ppocrv5/PP_OCRv5_mobile_rec.ncnn.param",
        "ppocrv5/PP_OCRv5_mobile_rec.ncnn.bin"
    );
    if (ret != 0)
    {
        __android_log_print(ANDROID_LOG_ERROR, "DaylitPPOCRv5", "load model failed: %d", ret);
        delete engine;
        return JNI_FALSE;
    }

    g_engine = engine;
    return JNI_TRUE;
}

JNIEXPORT jobjectArray JNICALL
Java_com_changakira_daylit_util_PpOcrV5Native_nativeRecognizeBitmap(
    JNIEnv* env,
    jobject /* thiz */,
    jobject bitmap,
    jint targetSize
)
{
    jclass resultCls = env->FindClass("com/changakira/daylit/util/PpOcrV5LineResult");
    if (!resultCls) return nullptr;
    jmethodID ctor = env->GetMethodID(
        resultCls,
        "<init>",
        "(Ljava/lang/String;FFFFIF[F)V"
    );
    if (!ctor) return nullptr;

    if (!bitmap)
    {
        return env->NewObjectArray(0, resultCls, nullptr);
    }

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS)
    {
        return env->NewObjectArray(0, resultCls, nullptr);
    }
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width <= 1 || info.height <= 1)
    {
        return env->NewObjectArray(0, resultCls, nullptr);
    }

    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS || !pixels)
    {
        return env->NewObjectArray(0, resultCls, nullptr);
    }

    cv::Mat rgba((int)info.height, (int)info.width, CV_8UC4, pixels, info.stride);
    cv::Mat rgb;
    cv::cvtColor(rgba, rgb, cv::COLOR_RGBA2RGB);
    AndroidBitmap_unlockPixels(env, bitmap);

    std::vector<OcrTextObject> rawObjects;
    {
        ncnn::MutexLockGuard guard(g_mutex);
        if (!g_engine)
        {
            return env->NewObjectArray(0, resultCls, nullptr);
        }
        g_engine->detect_and_recognize(rgb, (int)targetSize, rawObjects);
    }

    struct ValidLine
    {
        std::string text;
        float left;
        float top;
        float right;
        float bottom;
        int orientation;
        float confidence;
        std::vector<float> charCenters;
    };

    const float imgW = (float)info.width;
    const float imgH = (float)info.height;
    std::vector<ValidLine> valid;
    valid.reserve(rawObjects.size());

    for (size_t i = 0; i < rawObjects.size(); i++)
    {
        const OcrTextObject& obj = rawObjects[i];
        if (obj.chars.empty() || obj.rec_prob < 0.46f) continue;

        std::string text;
        std::vector<float> charCenters;
        PPOCRv5Engine::decode_text_and_positions(obj, text, charCenters);

        // Trim leading/trailing ASCII spaces while keeping charCenters aligned
        while (!text.empty() && text.front() == ' ' && !charCenters.empty())
        {
            text.erase(text.begin());
            charCenters.erase(charCenters.begin());
        }
        while (!text.empty() && text.back() == ' ' && !charCenters.empty())
        {
            text.pop_back();
            charCenters.pop_back();
        }
        if (text.empty()) continue;

        cv::Point2f corners[4];
        obj.rrect.points(corners);
        float minX = corners[0].x, maxX = corners[0].x;
        float minY = corners[0].y, maxY = corners[0].y;
        for (int k = 1; k < 4; k++)
        {
            minX = std::min(minX, corners[k].x);
            maxX = std::max(maxX, corners[k].x);
            minY = std::min(minY, corners[k].y);
            maxY = std::max(maxY, corners[k].y);
        }

        minX = std::max(0.f, std::min(imgW, minX));
        maxX = std::max(minX, std::min(imgW, maxX));
        minY = std::max(0.f, std::min(imgH, minY));
        maxY = std::max(minY, std::min(imgH, maxY));
        if (maxX - minX < 2.f || maxY - minY < 2.f) continue;

        ValidLine line;
        line.text = std::move(text);
        line.left = minX;
        line.top = minY;
        line.right = maxX;
        line.bottom = maxY;
        line.orientation = obj.orientation;
        line.confidence = obj.rec_prob;
        line.charCenters = std::move(charCenters);
        valid.push_back(std::move(line));
    }

    jobjectArray outArr = env->NewObjectArray((jsize)valid.size(), resultCls, nullptr);
    if (!outArr) return nullptr;

    for (size_t i = 0; i < valid.size(); i++)
    {
        const ValidLine& v = valid[i];
        jstring jText = env->NewStringUTF(v.text.c_str());
        jfloatArray jCenters = env->NewFloatArray((jsize)v.charCenters.size());
        if (jCenters && !v.charCenters.empty())
        {
            env->SetFloatArrayRegion(jCenters, 0, (jsize)v.charCenters.size(), v.charCenters.data());
        }
        jobject item = env->NewObject(
            resultCls,
            ctor,
            jText,
            v.left,
            v.top,
            v.right,
            v.bottom,
            (jint)v.orientation,
            v.confidence,
            jCenters
        );
        env->SetObjectArrayElement(outArr, (jsize)i, item);
        if (jText) env->DeleteLocalRef(jText);
        if (jCenters) env->DeleteLocalRef(jCenters);
        if (item) env->DeleteLocalRef(item);
    }

    return outArr;
}

} // extern "C"
