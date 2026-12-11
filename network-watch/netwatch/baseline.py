"""Learning logic. Pure functions so they are easy to test."""
import statistics
import time

TWO_PART_TLDS = {"co", "com", "org", "net", "gov", "ac", "edu"}


def registrable(domain):
    """Crude 'site' name: last two labels (three for names like example.co.uk)."""
    parts = domain.lower().strip(".").split(".")
    if len(parts) <= 2:
        return ".".join(parts)
    if len(parts[-1]) == 2 and parts[-2] in TWO_PART_TLDS:
        return ".".join(parts[-3:])
    return ".".join(parts[-2:])


def day_type(ts):
    """'wd' weekday or 'we' weekend, in the container's local time."""
    return "we" if time.localtime(ts).tm_wday >= 5 else "wd"


def bucket(ts):
    return (day_type(ts), time.localtime(ts).tm_hour)


def is_anomalous(history, value, min_value, min_samples=5):
    """True if value is far above what this device normally does in this time bucket.

    Threshold: mean + 4 * max(std, 0.5*mean, 5). Needs min_samples past hours and
    value >= min_value so tiny numbers never alert.
    """
    if len(history) < min_samples or value < min_value:
        return False
    mean = statistics.fmean(history)
    std = statistics.pstdev(history)
    return value > mean + 4 * max(std, 0.5 * mean, 5)


def learning_done(first_data_ts, learn_days, now=None):
    now = now or time.time()
    return first_data_ts is not None and now - first_data_ts >= learn_days * 86400
