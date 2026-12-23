import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';

/// Calculated broadcast date for one episode within a bulk scheduling plan.
///
/// Tracks both the relative week step from the previous row and whether an administrator
/// manually adjusted this entry so the preview can highlight overrides and gaps.
class ScheduledEpisodeRelease {
  /// Creates an immutable scheduled release entry for [episode] at [scheduledDateTime].
  ///
  /// Records [weeksFromPrevious] relative to the preceding entry and whether the date
  /// [isOverridden] manually.
  const ScheduledEpisodeRelease({
    required this.episode,
    required this.scheduledDateTime,
    this.weeksFromPrevious,
    this.isOverridden = false,
  });

  /// Episode that will receive [scheduledDateTime].
  final LatestEpisodeModel episode;

  /// Broadcast date and time scheduled for [episode], normalized to minute precision.
  final DateTime scheduledDateTime;

  /// Number of weeks separating this entry from the previous one in the schedule.
  ///
  /// `null` for the first entry, `0` when all entries share the same base date, and at least `1`
  /// in incremental weekly scheduling.
  final int? weeksFromPrevious;

  /// Whether an administrator manually adjusted this entry's date away from the computed cadence.
  final bool isOverridden;
}

/// Orders [episodes] deterministically so weekly scheduling follows natural broadcast progression.
///
/// Sorts ascending by anime title (case-insensitive), anime identifier, season, episode type,
/// episode number, and finally episode identifier as a stable tie-breaker.
List<LatestEpisodeModel> sortEpisodesForScheduling(
  Iterable<LatestEpisodeModel> episodes,
) {
  final sorted = episodes.toList();
  sorted.sort((a, b) {
    final titleCompare = a.animeTitle.toLowerCase().compareTo(
      b.animeTitle.toLowerCase(),
    );
    if (titleCompare != 0) return titleCompare;

    final animeCompare = a.animeId.compareTo(b.animeId);
    if (animeCompare != 0) return animeCompare;

    final seasonCompare = a.season.compareTo(b.season);
    if (seasonCompare != 0) return seasonCompare;

    final typeCompare = a.episodeType.index.compareTo(b.episodeType.index);
    if (typeCompare != 0) return typeCompare;

    final numberCompare = a.number.compareTo(b.number);
    if (numberCompare != 0) return numberCompare;

    return a.id.compareTo(b.id);
  });
  return sorted;
}

/// Computes the week interval between [previous] and [next] in a schedule.
///
/// When both episodes belong to the same anime, season, and episode type with increasing numbers,
/// the difference in episode numbers is preserved so missing episodes leave an accurate gap.
/// Across anime, season, or type boundaries, or when numbers do not increase, defaults to 1 week.
int weekGapBetween(LatestEpisodeModel previous, LatestEpisodeModel next) {
  final sameSequence =
      previous.animeId == next.animeId &&
      previous.season == next.season &&
      previous.episodeType == next.episodeType;

  if (sameSequence && next.number > previous.number) {
    return next.number - previous.number;
  }

  return 1;
}

/// Advances [dateTime] by [weeks] calendar weeks while preserving the wall-clock hour and minute.
///
/// Using calendar day arithmetic instead of adding a fixed [Duration] ensures daylight saving
/// time transitions never shift the broadcast time by an hour.
DateTime addWeeksPreservingWallTime(DateTime dateTime, int weeks) => DateTime(
  dateTime.year,
  dateTime.month,
  dateTime.day + (weeks * 7),
  dateTime.hour,
  dateTime.minute,
);

/// Builds a release date schedule for [orderedEpisodes] anchored at [baseDateTime].
///
/// Truncates [baseDateTime] to minute precision. When [incremental] is `false`, every episode
/// receives the same base timestamp (`weeksFromPrevious = 0` after the first). When `true`,
/// each subsequent episode advances by [weekGapBetween] weeks using [addWeeksPreservingWallTime].
List<ScheduledEpisodeRelease> computeReleaseDateSchedule({
  required List<LatestEpisodeModel> orderedEpisodes,
  required DateTime baseDateTime,
  required bool incremental,
}) {
  if (orderedEpisodes.isEmpty) return const [];

  final normalizedBase = _truncateToMinute(baseDateTime);
  final schedule = <ScheduledEpisodeRelease>[
    ScheduledEpisodeRelease(
      episode: orderedEpisodes.first,
      scheduledDateTime: normalizedBase,
    ),
  ];

  var current = normalizedBase;
  for (var i = 1; i < orderedEpisodes.length; i++) {
    if (!incremental) {
      schedule.add(
        ScheduledEpisodeRelease(
          episode: orderedEpisodes[i],
          scheduledDateTime: normalizedBase,
          weeksFromPrevious: 0,
        ),
      );
      continue;
    }

    final gap = weekGapBetween(orderedEpisodes[i - 1], orderedEpisodes[i]);
    current = addWeeksPreservingWallTime(current, gap);
    schedule.add(
      ScheduledEpisodeRelease(
        episode: orderedEpisodes[i],
        scheduledDateTime: current,
        weeksFromPrevious: gap,
      ),
    );
  }

  return schedule;
}

/// Overrides the scheduled date at [index] and cascades the adjustment to all following entries.
///
/// Entries before [index] remain untouched so earlier manual adjustments are preserved. The entry
/// at [index] is marked as overridden while keeping its [ScheduledEpisodeRelease.weeksFromPrevious],
/// and every subsequent entry is recomputed sequentially from [newDateTime] using [weekGapBetween].
///
/// Throws a [RangeError] if [index] is outside the bounds of [schedule].
List<ScheduledEpisodeRelease> overrideScheduledDateAt({
  required List<ScheduledEpisodeRelease> schedule,
  required int index,
  required DateTime newDateTime,
}) {
  RangeError.checkValidIndex(index, schedule, 'index');

  final normalizedNew = _truncateToMinute(newDateTime);
  final updated = List<ScheduledEpisodeRelease>.from(schedule);
  final target = schedule[index];

  updated[index] = ScheduledEpisodeRelease(
    episode: target.episode,
    scheduledDateTime: normalizedNew,
    weeksFromPrevious: target.weeksFromPrevious,
    isOverridden: true,
  );

  var current = normalizedNew;
  for (var i = index + 1; i < schedule.length; i++) {
    final gap = weekGapBetween(schedule[i - 1].episode, schedule[i].episode);
    current = addWeeksPreservingWallTime(current, gap);
    updated[i] = ScheduledEpisodeRelease(
      episode: schedule[i].episode,
      scheduledDateTime: current,
      weeksFromPrevious: gap,
    );
  }

  return updated;
}

/// Returns [dateTime] truncated to minute precision.
DateTime _truncateToMinute(DateTime dateTime) => DateTime(
  dateTime.year,
  dateTime.month,
  dateTime.day,
  dateTime.hour,
  dateTime.minute,
);
