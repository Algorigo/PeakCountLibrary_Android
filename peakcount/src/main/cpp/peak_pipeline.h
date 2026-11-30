#ifndef PEAKCOUNT_PEAK_PIPELINE_H
#define PEAKCOUNT_PEAK_PIPELINE_H

#include <vector>

namespace peakcount {

// Peak acceptance bounds passed to signalgo::find_peaks.
// A negative value means "unbounded", following signalgo's convention.
struct PeakCriteria {
    double min_prominence;
    double max_prominence;
    double min_width;
    double max_width;
    int wlen;
    double rel_height;
};

// Replaces samples in place with ema(subtract_ema(samples, subtract_alpha), ema_alpha).
// Produces the same values as calling signalgo::subtract_ema and then signalgo::ema,
// in one pass and without allocating.
void detrend_and_smooth(std::vector<double>& samples, double subtract_alpha, double ema_alpha);

// Filters samples with detrend_and_smooth and counts the peaks that meet criteria.
// Returns 0 for an empty input.
int count_peaks(std::vector<double> samples, double subtract_alpha, double ema_alpha,
                const PeakCriteria& criteria);

} // namespace peakcount

#endif
