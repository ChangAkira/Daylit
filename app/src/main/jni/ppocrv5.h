// Adapted from nihui/ncnn-android-ppocrv5 (BSD 3-Clause License)
// Stripped camera & 60MB demo font dependencies for pure offline Bitmap OCR with per-character CTC positions.

#ifndef DAYLIT_PPOCRV5_H
#define DAYLIT_PPOCRV5_H

#include <android/asset_manager.h>
#include <opencv2/core/core.hpp>
#include <net.h>
#include <string>
#include <vector>

struct RecognizedChar
{
    int id;
    float prob;
    float pos_ratio; // 0.0 ~ 1.0 along the recognized line
};

struct OcrTextObject
{
    cv::RotatedRect rrect;
    int orientation;
    float det_prob;
    float rec_prob;
    std::vector<RecognizedChar> chars;
};

class PPOCRv5Engine
{
public:
    PPOCRv5Engine();
    ~PPOCRv5Engine();

    int load(
        AAssetManager* mgr,
        const char* det_parampath,
        const char* det_modelpath,
        const char* rec_parampath,
        const char* rec_modelpath
    );

    int detect_and_recognize(
        const cv::Mat& rgb,
        int target_size,
        std::vector<OcrTextObject>& objects
    ) const;

    static void decode_text_and_positions(
        const OcrTextObject& obj,
        std::string& out_utf8,
        std::vector<float>& out_utf16_unit_centers
    );

private:
    int detect(const cv::Mat& rgb, int target_size, std::vector<OcrTextObject>& objects) const;
    int recognize(const cv::Mat& rgb, OcrTextObject& object) const;

    ncnn::Net ppocrv5_det;
    ncnn::Net ppocrv5_rec;
    bool loaded;
};

#endif // DAYLIT_PPOCRV5_H
