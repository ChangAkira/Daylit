// Adapted from nihui/ncnn-android-ppocrv5 (BSD 3-Clause License)

#include "ppocrv5.h"

#include <cpu.h>
#include <net.h>
#include <opencv2/core/core.hpp>
#include <opencv2/imgproc/imgproc.hpp>
#include <algorithm>
#include <cmath>

#include "ppocrv5_dict.h"

static double contour_score(const cv::Mat& binary, const std::vector<cv::Point>& contour)
{
    cv::Rect rect = cv::boundingRect(contour);
    if (rect.x < 0) rect.x = 0;
    if (rect.y < 0) rect.y = 0;
    if (rect.x + rect.width > binary.cols) rect.width = binary.cols - rect.x;
    if (rect.y + rect.height > binary.rows) rect.height = binary.rows - rect.y;
    if (rect.width <= 0 || rect.height <= 0) return 0.0;

    cv::Mat binROI = binary(rect);
    cv::Mat mask = cv::Mat::zeros(rect.height, rect.width, CV_8U);
    std::vector<cv::Point> roiContour;
    roiContour.reserve(contour.size());
    for (size_t i = 0; i < contour.size(); i++)
    {
        roiContour.push_back(cv::Point(contour[i].x - rect.x, contour[i].y - rect.y));
    }
    std::vector<std::vector<cv::Point> > roiContours = {roiContour};
    cv::fillPoly(mask, roiContours, cv::Scalar(255));

    double score = cv::mean(binROI, mask).val[0];
    return score / 255.0;
}

static cv::Mat get_rotate_crop_image(const cv::Mat& rgb, const OcrTextObject& object)
{
    const int orientation = object.orientation;
    const float rw = std::max(object.rrect.size.width, 1.f);
    const float rh = std::max(object.rrect.size.height, 1.f);

    const int target_height = 48;
    const int target_width = std::max(8, (int)std::round(rh * target_height / rw));

    cv::Mat dst;
    cv::Point2f corners[4];
    object.rrect.points(corners);

    if (orientation == 0)
    {
        std::vector<cv::Point2f> src_pts(3);
        src_pts[0] = corners[0];
        src_pts[1] = corners[1];
        src_pts[2] = corners[3];

        std::vector<cv::Point2f> dst_pts(3);
        dst_pts[0] = cv::Point2f(0.f, 0.f);
        dst_pts[1] = cv::Point2f((float)target_width, 0.f);
        dst_pts[2] = cv::Point2f(0.f, (float)target_height);

        cv::Mat tm = cv::getAffineTransform(src_pts, dst_pts);
        cv::warpAffine(rgb, dst, tm, cv::Size(target_width, target_height), cv::INTER_LINEAR, cv::BORDER_REPLICATE);
    }
    else
    {
        std::vector<cv::Point2f> src_pts(3);
        src_pts[0] = corners[2];
        src_pts[1] = corners[3];
        src_pts[2] = corners[1];

        std::vector<cv::Point2f> dst_pts(3);
        dst_pts[0] = cv::Point2f(0.f, 0.f);
        dst_pts[1] = cv::Point2f((float)target_width, 0.f);
        dst_pts[2] = cv::Point2f(0.f, (float)target_height);

        cv::Mat tm = cv::getAffineTransform(src_pts, dst_pts);
        cv::warpAffine(rgb, dst, tm, cv::Size(target_width, target_height), cv::INTER_LINEAR, cv::BORDER_REPLICATE);
    }

    return dst;
}

static size_t count_utf16_code_units(const char* utf8)
{
    size_t units = 0;
    const unsigned char* s = (const unsigned char*)utf8;
    while (*s)
    {
        unsigned char c = *s;
        if (c < 0x80)
        {
            units += 1;
            s += 1;
        }
        else if ((c & 0xE0) == 0xC0)
        {
            units += 1;
            s += (s[1] ? 2 : 1);
        }
        else if ((c & 0xF0) == 0xE0)
        {
            units += 1;
            if (!s[1]) s += 1;
            else if (!s[2]) s += 2;
            else s += 3;
        }
        else
        {
            // 4-byte UTF-8 surrogate pair -> 2 UTF-16 code units in Java/Kotlin String
            units += 2;
            int step = 1;
            while (step < 4 && s[step]) step++;
            s += step;
        }
    }
    return units;
}

PPOCRv5Engine::PPOCRv5Engine() : loaded(false)
{
}

PPOCRv5Engine::~PPOCRv5Engine()
{
    ppocrv5_det.clear();
    ppocrv5_rec.clear();
}

int PPOCRv5Engine::load(
    AAssetManager* mgr,
    const char* det_parampath,
    const char* det_modelpath,
    const char* rec_parampath,
    const char* rec_modelpath
)
{
    ppocrv5_det.clear();
    ppocrv5_rec.clear();

    const int big_threads = std::max(1, std::min(4, ncnn::get_big_cpu_count()));

    ppocrv5_det.opt.num_threads = big_threads;
    ppocrv5_det.opt.use_fp16_packed = true;
    ppocrv5_det.opt.use_fp16_storage = true;
    ppocrv5_det.opt.use_fp16_arithmetic = true;

    if (ppocrv5_det.load_param(mgr, det_parampath) != 0) return -1;
    if (ppocrv5_det.load_model(mgr, det_modelpath) != 0) return -2;

    ppocrv5_rec.opt.num_threads = big_threads;
    ppocrv5_rec.opt.use_fp16_packed = true;
    ppocrv5_rec.opt.use_fp16_storage = true;
    ppocrv5_rec.opt.use_fp16_arithmetic = true;

    if (ppocrv5_rec.load_param(mgr, rec_parampath) != 0) return -3;
    if (ppocrv5_rec.load_model(mgr, rec_modelpath) != 0) return -4;

    loaded = true;
    return 0;
}

int PPOCRv5Engine::detect(const cv::Mat& rgb, int target_size, std::vector<OcrTextObject>& objects) const
{
    if (!loaded || rgb.empty()) return -1;

    const int img_w = rgb.cols;
    const int img_h = rgb.rows;
    const int target_stride = 32;
    const int effective_target = std::max(320, target_size);

    int w = img_w;
    int h = img_h;
    float scale = 1.f;
    if (std::max(w, h) > effective_target)
    {
        if (w > h)
        {
            scale = (float)effective_target / w;
            w = effective_target;
            h = std::max(1, (int)std::round(h * scale));
        }
        else
        {
            scale = (float)effective_target / h;
            h = effective_target;
            w = std::max(1, (int)std::round(w * scale));
        }
    }

    ncnn::Mat in = ncnn::Mat::from_pixels_resize(rgb.data, ncnn::Mat::PIXEL_RGB2BGR, img_w, img_h, w, h);

    int wpad = (w + target_stride - 1) / target_stride * target_stride - w;
    int hpad = (h + target_stride - 1) / target_stride * target_stride - h;
    ncnn::Mat in_pad;
    ncnn::copy_make_border(in, in_pad, hpad / 2, hpad - hpad / 2, wpad / 2, wpad - wpad / 2, ncnn::BORDER_CONSTANT, 114.f);

    const float mean_vals[3] = {0.485f * 255.f, 0.456f * 255.f, 0.406f * 255.f};
    const float norm_vals[3] = {1.f / 0.229f / 255.f, 1.f / 0.224f / 255.f, 1.f / 0.225f / 255.f};
    in_pad.substract_mean_normalize(mean_vals, norm_vals);

    ncnn::Extractor ex = ppocrv5_det.create_extractor();
    ex.input("in0", in_pad);

    ncnn::Mat out;
    if (ex.extract("out0", out) != 0) return -2;

    const float denorm_vals[1] = {255.f};
    out.substract_mean_normalize(0, denorm_vals);

    cv::Mat pred(out.h, out.w, CV_8UC1);
    out.to_pixels(pred.data, ncnn::Mat::PIXEL_GRAY);

    cv::Mat bitmap;
    const float threshold = 0.28f;
    cv::threshold(pred, bitmap, threshold * 255.f, 255.f, cv::THRESH_BINARY);

    const float box_thresh = 0.53f;
    const float enlarge_ratio = 1.95f;
    const float min_size = std::max(2.5f, 3.f * scale);
    const size_t max_candidates = 1000;

    std::vector<std::vector<cv::Point> > contours;
    std::vector<cv::Vec4i> hierarchy;
    cv::findContours(bitmap, contours, hierarchy, cv::RETR_LIST, cv::CHAIN_APPROX_SIMPLE);
    if (contours.size() > max_candidates)
    {
        contours.resize(max_candidates);
    }

    for (size_t i = 0; i < contours.size(); i++)
    {
        const std::vector<cv::Point>& contour = contours[i];
        if (contour.size() <= 2) continue;

        double score = contour_score(pred, contour);
        if (score < box_thresh) continue;

        cv::RotatedRect rrect = cv::minAreaRect(contour);
        float rrect_maxwh = std::max(rrect.size.width, rrect.size.height);
        if (rrect_maxwh < min_size) continue;

        int orientation = 0;
        if (rrect.angle >= -30 && rrect.angle <= 30 && rrect.size.height > rrect.size.width * 2.7f)
        {
            orientation = 1;
        }
        if ((rrect.angle <= -60 || rrect.angle >= 60) && rrect.size.width > rrect.size.height * 2.7f)
        {
            orientation = 1;
        }

        if (rrect.angle < -30)
        {
            rrect.angle += 180;
        }
        if (orientation == 0 && rrect.angle < 30)
        {
            rrect.angle += 90;
            std::swap(rrect.size.width, rrect.size.height);
        }
        if (orientation == 1 && rrect.angle >= 60)
        {
            rrect.angle -= 90;
            std::swap(rrect.size.width, rrect.size.height);
        }

        rrect.size.height += rrect.size.width * (enlarge_ratio - 1.f);
        rrect.size.width *= enlarge_ratio;

        rrect.center.x = (rrect.center.x - (wpad / 2)) / scale;
        rrect.center.y = (rrect.center.y - (hpad / 2)) / scale;
        rrect.size.width = rrect.size.width / scale;
        rrect.size.height = rrect.size.height / scale;

        OcrTextObject obj;
        obj.rrect = rrect;
        obj.orientation = orientation;
        obj.det_prob = (float)score;
        obj.rec_prob = 0.f;
        objects.push_back(obj);
    }

    return 0;
}

int PPOCRv5Engine::recognize(const cv::Mat& rgb, OcrTextObject& object) const
{
    cv::Mat roi = get_rotate_crop_image(rgb, object);
    if (roi.empty()) return -1;

    ncnn::Mat in = ncnn::Mat::from_pixels(roi.data, ncnn::Mat::PIXEL_RGB2BGR, roi.cols, roi.rows);

    const float mean_vals[3] = {127.5f, 127.5f, 127.5f};
    const float norm_vals[3] = {1.f / 127.5f, 1.f / 127.5f, 1.f / 127.5f};
    in.substract_mean_normalize(mean_vals, norm_vals);

    ncnn::Extractor ex = ppocrv5_rec.create_extractor();
    ex.input("in0", in);

    ncnn::Mat out;
    if (ex.extract("out0", out) != 0 || out.h <= 0) return -2;

    int last_token = 0;
    float prob_sum = 0.f;
    int prob_count = 0;
    const float total_steps = (float)std::max(1, out.h);

    for (int i = 0; i < out.h; i++)
    {
        const float* p = out.row(i);
        int index = 0;
        float max_score = -9999.f;
        for (int j = 0; j < out.w; j++)
        {
            float score = *p++;
            if (score > max_score)
            {
                max_score = score;
                index = j;
            }
        }

        if (last_token == index)
        {
            // Extend center slightly when a character spans multiple consecutive CTC timesteps
            if (index > 0 && !object.chars.empty())
            {
                float step_pos = ((float)i + 0.5f) / total_steps;
                object.chars.back().pos_ratio = 0.5f * (object.chars.back().pos_ratio + step_pos);
                if (max_score > object.chars.back().prob)
                {
                    object.chars.back().prob = max_score;
                }
            }
            continue;
        }
        last_token = index;

        if (index <= 0) continue;

        RecognizedChar ch;
        ch.id = index - 1;
        ch.prob = max_score;
        ch.pos_ratio = ((float)i + 0.5f) / total_steps;
        object.chars.push_back(ch);

        prob_sum += max_score;
        prob_count++;
    }

    object.rec_prob = prob_count > 0 ? (prob_sum / prob_count) : 0.f;
    return 0;
}

int PPOCRv5Engine::detect_and_recognize(
    const cv::Mat& rgb,
    int target_size,
    std::vector<OcrTextObject>& objects
) const
{
    if (!loaded || rgb.empty()) return -1;
    cv::setNumThreads(1);

    detect(rgb, target_size, objects);
    if (objects.empty()) return 0;

    for (int i = 0; i < (int)objects.size(); i++)
    {
        recognize(rgb, objects[i]);
    }
    return 0;
}

void PPOCRv5Engine::decode_text_and_positions(
    const OcrTextObject& obj,
    std::string& out_utf8,
    std::vector<float>& out_utf16_unit_centers
)
{
    out_utf8.clear();
    out_utf16_unit_centers.clear();
    for (size_t i = 0; i < obj.chars.size(); i++)
    {
        const RecognizedChar& ch = obj.chars[i];
        const float pos = std::max(0.f, std::min(1.f, ch.pos_ratio));
        if (ch.id < 0 || (size_t)ch.id >= character_dict_size)
        {
            if (!out_utf8.empty() && out_utf8.back() != ' ')
            {
                out_utf8 += ' ';
                out_utf16_unit_centers.push_back(pos);
            }
            continue;
        }
        const char* glyph = character_dict[ch.id];
        if (!glyph || !glyph[0]) continue;
        size_t units = count_utf16_code_units(glyph);
        if (units == 0) continue;
        out_utf8 += glyph;
        for (size_t u = 0; u < units; u++)
        {
            out_utf16_unit_centers.push_back(pos);
        }
    }
}
