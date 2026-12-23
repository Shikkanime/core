import 'package:flutter/foundation.dart';
import 'package:shikkanime_admin/core/episodes/release_date_scheduler.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';

/// State of the bulk episode release date dialog.
///
/// Holds the deterministically sorted episodes, the anchor broadcast timestamp, the incremental
/// weekly toggle, any cascading per-episode manual overrides, and the submission lifecycle.
class BulkReleaseDateDialogViewModel extends ChangeNotifier {
  /// Creates a dialog view model for [episodes], sorting them into natural scheduling order.
  BulkReleaseDateDialogViewModel(Iterable<LatestEpisodeModel> episodes)
    : _orderedEpisodes = sortEpisodesForScheduling(episodes);

  final List<LatestEpisodeModel> _orderedEpisodes;
  DateTime? _baseDateTime;
  bool _isIncremental = false;
  List<ScheduledEpisodeRelease> _schedule = const [];
  bool _isSubmitting = false;
  String? _error;

  /// Selected episodes in deterministic scheduling order.
  List<LatestEpisodeModel> get orderedEpisodes =>
      List.unmodifiable(_orderedEpisodes);

  /// Anchor broadcast timestamp truncated to minute precision, or `null` until chosen.
  DateTime? get baseDateTime => _baseDateTime;

  /// Whether subsequent episodes advance weekly instead of sharing [baseDateTime].
  bool get isIncremental => _isIncremental;

  /// Current calculated release date plan for [orderedEpisodes].
  List<ScheduledEpisodeRelease> get schedule => List.unmodifiable(_schedule);

  /// Whether the per-episode schedule preview should be displayed in the dialog.
  ///
  /// Previewing individual dates is only useful once a start date is chosen and weekly
  /// stepping is enabled so each episode can have a distinct timestamp or override.
  bool get showPreview => _baseDateTime != null && _isIncremental;

  /// Whether at least one episode in [schedule] has been manually adjusted by the administrator.
  bool get hasManualOverrides => _schedule.any((entry) => entry.isOverridden);

  /// Whether the dialog has valid input and is idle so the administrator can submit.
  bool get canSubmit =>
      _baseDateTime != null && _orderedEpisodes.isNotEmpty && !_isSubmitting;

  /// Whether a bulk update submission is currently in flight.
  bool get isSubmitting => _isSubmitting;

  /// Error message returned by the last failed submission, or `null`.
  String? get error => _error;

  /// Sets the start broadcast timestamp and recomputes the full schedule from it.
  ///
  /// Truncates [dateTime] to minute precision, clears any previous submission error, and discards
  /// prior manual overrides because the anchor changed.
  void setBaseDateTime(DateTime dateTime) {
    _baseDateTime = DateTime(
      dateTime.year,
      dateTime.month,
      dateTime.day,
      dateTime.hour,
      dateTime.minute,
    );
    _error = null;
    _schedule = computeReleaseDateSchedule(
      orderedEpisodes: _orderedEpisodes,
      baseDateTime: _baseDateTime!,
      incremental: _isIncremental,
    );
    notifyListeners();
  }

  /// Toggles incremental weekly scheduling to [value] and recomputes the
  /// schedule when a start date is set.
  void setIncremental(bool value) {
    if (_isIncremental == value) return;
    _isIncremental = value;
    _error = null;
    if (_baseDateTime != null) {
      _schedule = computeReleaseDateSchedule(
        orderedEpisodes: _orderedEpisodes,
        baseDateTime: _baseDateTime!,
        incremental: _isIncremental,
      );
    }
    notifyListeners();
  }

  /// Manually adjusts the scheduled timestamp at [index] to [newDateTime] and
  /// cascades it to following episodes.
  ///
  /// Throws a [RangeError] if [index] is outside the bounds of [schedule].
  void overrideEpisodeDate(int index, DateTime newDateTime) {
    _schedule = overrideScheduledDateAt(
      schedule: _schedule,
      index: index,
      newDateTime: newDateTime,
    );
    _error = null;
    notifyListeners();
  }

  /// Discards all manual overrides and restores the computed schedule from [baseDateTime].
  void resetOverrides() {
    if (_baseDateTime == null) return;
    _error = null;
    _schedule = computeReleaseDateSchedule(
      orderedEpisodes: _orderedEpisodes,
      baseDateTime: _baseDateTime!,
      incremental: _isIncremental,
    );
    notifyListeners();
  }

  /// Builds the episode-identifier-to-timestamp payload expected by the bulk update endpoint.
  Map<String, DateTime> buildUpdatesMap() => {
    for (final item in _schedule) item.episode.id: item.scheduledDateTime,
  };

  /// Submits the scheduled updates through [onSubmit] and tracks loading and error state.
  ///
  /// Returns `true` when [onSubmit] succeeds (`null` error), or `false` when submission is
  /// disallowed or [onSubmit] returns an error message.
  Future<bool> submit(
    Future<String?> Function(Map<String, DateTime> updates) onSubmit,
  ) async {
    if (!canSubmit) return false;

    _isSubmitting = true;
    _error = null;
    notifyListeners();

    final error = await onSubmit(buildUpdatesMap());

    _isSubmitting = false;
    _error = error;
    notifyListeners();

    return error == null;
  }
}
