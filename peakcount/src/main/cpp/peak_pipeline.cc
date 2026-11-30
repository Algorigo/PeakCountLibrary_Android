#include "peak_pipeline.h"

#include <cstddef>
#include <utility>

#include "signalgo.h"

namespace peakcount {

void detrend_and_smooth(std::vector<double>& samples, const double subtract_alpha,
                        const double ema_alpha) {
    if (samples.empty()) {
        return;
    }
    // Each statement mirrors the expression signalgo::subtract_ema and signalgo::ema
    // evaluate for the same sample, so the results stay bit-identical.
    const double baseline_keep = 1.0 - subtract_alpha;
    const double smooth_keep = 1.0 - ema_alpha;

    double x = samples[0];
    double baseline = x;
    double detrended = x - baseline;
    double smoothed = detrended;
    samples[0] = smoothed;

    for (std::size_t i = 1; i < samples.size(); ++i) {
        x = samples[i];
        baseline = baseline * baseline_keep + x * subtract_alpha;
        detrended = x - baseline;
        smoothed = smoothed * smooth_keep + detrended * ema_alpha;
        samples[i] = smoothed;
    }
}

int count_peaks(std::vector<double> samples, const double subtract_alpha, const double ema_alpha,
                const PeakCriteria& criteria) {
    if (samples.empty()) {
        return 0;
    }
    detrend_and_smooth(samples, subtract_alpha, ema_alpha);

    // signalgo::find_peaks computes prominences only when a minimum prominence or a
    // width bound is set, so a maximum prominence alone would be ignored. Prominence is
    // never negative, so a minimum of 0 accepts every peak and enables that stage.
    double min_prominence = criteria.min_prominence;
    if (criteria.max_prominence >= 0 && min_prominence < 0) {
        min_prominence = 0.0;
    }

    const auto peaks = signalgo::find_peaks(std::move(samples), min_prominence,
                                            criteria.max_prominence, criteria.min_width,
                                            criteria.max_width, criteria.wlen,
                                            criteria.rel_height);
    return static_cast<int>(peaks.size());
}

} // namespace peakcount
