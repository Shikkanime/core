import 'package:flutter_test/flutter_test.dart';
import 'package:shikkanime_admin/core/episodes/release_date_scheduler.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';

LatestEpisodeModel _episode({
  required String id,
  String animeId = 'anime-1',
  String animeTitle = 'Frieren',
  int season = 1,
  EpisodeType episodeType = EpisodeType.EPISODE,
  required int number,
  DateTime? releaseDateTime,
}) => LatestEpisodeModel(
  id,
  animeId,
  animeTitle,
  season,
  episodeType,
  number,
  releaseDateTime ?? DateTime(2026, 1, 1, 18),
  'Episode $number',
  1,
  1,
);

void main() {
  group('sortEpisodesForScheduling', () {
    test('sorts by animeTitle (case-insensitive), animeId, season, type, number, and id', () {
      final input = [
        _episode(
          id: 'ep-b',
          animeId: 'a2',
          animeTitle: 'beta',
          season: 1,
          number: 1,
        ),
        _episode(
          id: 'ep-a-s2',
          animeId: 'a1',
          animeTitle: 'Alpha',
          season: 2,
          number: 1,
        ),
        _episode(
          id: 'ep-a-special',
          animeId: 'a1',
          animeTitle: 'alpha',
          season: 1,
          episodeType: EpisodeType.SPECIAL,
          number: 1,
        ),
        _episode(
          id: 'ep-a-2-z',
          animeId: 'a1',
          animeTitle: 'Alpha',
          season: 1,
          number: 2,
        ),
        _episode(
          id: 'ep-a-2-a',
          animeId: 'a1',
          animeTitle: 'Alpha',
          season: 1,
          number: 2,
        ),
        _episode(
          id: 'ep-a-other-anime',
          animeId: 'a0',
          animeTitle: 'alpha',
          season: 1,
          number: 5,
        ),
        _episode(
          id: 'ep-a-1',
          animeId: 'a1',
          animeTitle: 'ALPHA',
          season: 1,
          number: 1,
        ),
      ];

      final originalOrder = input.map((e) => e.id).toList();
      final sorted = sortEpisodesForScheduling(input);

      expect(input.map((e) => e.id).toList(), originalOrder);
      expect(sorted.map((e) => e.id).toList(), [
        'ep-a-other-anime',
        'ep-a-1',
        'ep-a-2-a',
        'ep-a-2-z',
        'ep-a-special',
        'ep-a-s2',
        'ep-b',
      ]);
    });
  });

  group('weekGapBetween', () {
    test('returns episode number delta for same anime, season, and type', () {
      final ep1 = _episode(id: '1', number: 1);
      final ep2 = _episode(id: '2', number: 2);
      final ep5 = _episode(id: '5', number: 5);

      expect(weekGapBetween(ep1, ep2), 1);
      expect(weekGapBetween(ep1, ep5), 4);
      expect(weekGapBetween(ep2, ep5), 3);
    });

    test('returns 1 across anime, season, or episode type boundaries', () {
      final s1Ep12 = _episode(id: '1', animeId: 'a1', season: 1, number: 12);
      final s2Ep1 = _episode(id: '2', animeId: 'a1', season: 2, number: 1);
      final s2Ep4 = _episode(id: '3', animeId: 'a1', season: 2, number: 4);
      final special = _episode(
        id: '4',
        animeId: 'a1',
        season: 1,
        episodeType: EpisodeType.SPECIAL,
        number: 15,
      );
      final otherAnime = _episode(
        id: '5',
        animeId: 'a2',
        animeTitle: 'Other',
        season: 1,
        number: 20,
      );

      expect(weekGapBetween(s1Ep12, s2Ep1), 1);
      expect(weekGapBetween(s1Ep12, s2Ep4), 1);
      expect(weekGapBetween(s1Ep12, special), 1);
      expect(weekGapBetween(s1Ep12, otherAnime), 1);
    });

    test('returns 1 when episode numbers are equal or decreasing', () {
      final ep5a = _episode(id: 'a', number: 5);
      final ep5b = _episode(id: 'b', number: 5);
      final ep3 = _episode(id: 'c', number: 3);

      expect(weekGapBetween(ep5a, ep5b), 1);
      expect(weekGapBetween(ep5a, ep3), 1);
    });
  });

  group('addWeeksPreservingWallTime', () {
    test('preserves wall-clock hour and minute across DST spring and fall transitions', () {
      // Spans both US (March 8) and EU (March 29) spring-forward DST transitions.
      final beforeSpringDst = DateTime(2026, 3, 1, 18, 30, 45);
      final afterSpringDst = addWeeksPreservingWallTime(beforeSpringDst, 6);

      expect(afterSpringDst, DateTime(2026, 4, 12, 18, 30));
      expect(afterSpringDst.hour, 18);
      expect(afterSpringDst.minute, 30);
      expect(afterSpringDst.second, 0);

      // Spans both EU (October 25) and US (November 1) fall-back DST transitions.
      final beforeFallDst = DateTime(2026, 10, 18, 18, 30);
      final afterFallDst = addWeeksPreservingWallTime(beforeFallDst, 4);

      expect(afterFallDst, DateTime(2026, 11, 15, 18, 30));
      expect(afterFallDst.hour, 18);
      expect(afterFallDst.minute, 30);
    });
  });

  group('computeReleaseDateSchedule', () {
    test('returns empty list for empty input', () {
      final result = computeReleaseDateSchedule(
        orderedEpisodes: const [],
        baseDateTime: DateTime(2026, 1, 4, 18, 30),
        incremental: true,
      );

      expect(result, isEmpty);
    });

    test('schedules contiguous episodes weekly and truncates base seconds', () {
      final episodes = [
        _episode(id: '1', number: 1),
        _episode(id: '2', number: 2),
        _episode(id: '3', number: 3),
      ];

      final schedule = computeReleaseDateSchedule(
        orderedEpisodes: episodes,
        baseDateTime: DateTime(2026, 1, 4, 18, 30, 59, 999),
        incremental: true,
      );

      expect(schedule, hasLength(3));
      expect(schedule[0].scheduledDateTime, DateTime(2026, 1, 4, 18, 30));
      expect(schedule[0].weeksFromPrevious, isNull);
      expect(schedule[0].isOverridden, isFalse);

      expect(schedule[1].scheduledDateTime, DateTime(2026, 1, 11, 18, 30));
      expect(schedule[1].weeksFromPrevious, 1);
      expect(schedule[1].isOverridden, isFalse);

      expect(schedule[2].scheduledDateTime, DateTime(2026, 1, 18, 18, 30));
      expect(schedule[2].weeksFromPrevious, 1);
      expect(schedule[2].isOverridden, isFalse);
    });

    test('accounts for single and multi-episode gaps within a sequence', () {
      final episodes = [
        _episode(id: '1', number: 1),
        _episode(id: '3', number: 3),
        _episode(id: '6', number: 6),
      ];

      final schedule = computeReleaseDateSchedule(
        orderedEpisodes: episodes,
        baseDateTime: DateTime(2026, 1, 4, 17, 0),
        incremental: true,
      );

      expect(schedule[0].scheduledDateTime, DateTime(2026, 1, 4, 17, 0));
      expect(schedule[0].weeksFromPrevious, isNull);

      expect(schedule[1].scheduledDateTime, DateTime(2026, 1, 18, 17, 0));
      expect(schedule[1].weeksFromPrevious, 2);

      expect(schedule[2].scheduledDateTime, DateTime(2026, 2, 8, 17, 0));
      expect(schedule[2].weeksFromPrevious, 3);
    });

    test(
      'steps by 1 week across season, episode type, and anime boundaries',
      () {
        final episodes = [
          _episode(
            id: '1',
            animeId: 'a1',
            animeTitle: 'Alpha',
            season: 1,
            number: 12,
          ),
          _episode(
            id: '2',
            animeId: 'a1',
            animeTitle: 'Alpha',
            season: 1,
            episodeType: EpisodeType.SPECIAL,
            number: 1,
          ),
          _episode(
            id: '3',
            animeId: 'a1',
            animeTitle: 'Alpha',
            season: 2,
            number: 1,
          ),
          _episode(
            id: '4',
            animeId: 'a2',
            animeTitle: 'Beta',
            season: 1,
            number: 5,
          ),
        ];

        final schedule = computeReleaseDateSchedule(
          orderedEpisodes: episodes,
          baseDateTime: DateTime(2026, 1, 4, 18, 0),
          incremental: true,
        );

        expect(schedule.map((e) => e.weeksFromPrevious).toList(), [
          null,
          1,
          1,
          1,
        ]);
        expect(schedule.map((e) => e.scheduledDateTime).toList(), [
          DateTime(2026, 1, 4, 18, 0),
          DateTime(2026, 1, 11, 18, 0),
          DateTime(2026, 1, 18, 18, 0),
          DateTime(2026, 1, 25, 18, 0),
        ]);
      },
    );

    test(
      'assigns identical base date to all episodes when non-incremental',
      () {
        final episodes = [
          _episode(id: '1', number: 1),
          _episode(id: '3', number: 3),
          _episode(id: '5', number: 5),
        ];

        final schedule = computeReleaseDateSchedule(
          orderedEpisodes: episodes,
          baseDateTime: DateTime(2026, 1, 4, 18, 15, 30),
          incremental: false,
        );

        expect(schedule[0].scheduledDateTime, DateTime(2026, 1, 4, 18, 15));
        expect(schedule[0].weeksFromPrevious, isNull);
        expect(schedule[1].scheduledDateTime, DateTime(2026, 1, 4, 18, 15));
        expect(schedule[1].weeksFromPrevious, 0);
        expect(schedule[2].scheduledDateTime, DateTime(2026, 1, 4, 18, 15));
        expect(schedule[2].weeksFromPrevious, 0);
      },
    );
  });

  group('overrideScheduledDateAt', () {
    test('leaves prefix untouched, marks index overridden, and cascades gap-aware suffix', () {
      final episodes = [
        _episode(id: '1', number: 1),
        _episode(id: '2', number: 2),
        _episode(id: '3', number: 3),
        _episode(id: '5', number: 5),
        _episode(id: '6', number: 6),
      ];
      final initial = computeReleaseDateSchedule(
        orderedEpisodes: episodes,
        baseDateTime: DateTime(2026, 1, 4, 18, 0),
        incremental: true,
      );

      // Push episode 3 by one extra week (broadcast break) and shift time to 19:00.
      final overridden = overrideScheduledDateAt(
        schedule: initial,
        index: 2,
        newDateTime: DateTime(2026, 1, 25, 19, 0, 42),
      );

      // Prefix untouched.
      expect(overridden[0].scheduledDateTime, DateTime(2026, 1, 4, 18, 0));
      expect(overridden[0].isOverridden, isFalse);
      expect(overridden[1].scheduledDateTime, DateTime(2026, 1, 11, 18, 0));
      expect(overridden[1].isOverridden, isFalse);

      // Overridden index keeps weeksFromPrevious, truncates seconds, sets isOverridden.
      expect(overridden[2].scheduledDateTime, DateTime(2026, 1, 25, 19, 0));
      expect(overridden[2].weeksFromPrevious, 1);
      expect(overridden[2].isOverridden, isTrue);

      // Suffix cascades with gap of 2 (ep 3 -> ep 5) and gap of 1 (ep 5 -> ep 6).
      expect(overridden[3].scheduledDateTime, DateTime(2026, 2, 8, 19, 0));
      expect(overridden[3].weeksFromPrevious, 2);
      expect(overridden[3].isOverridden, isFalse);

      expect(overridden[4].scheduledDateTime, DateTime(2026, 2, 15, 19, 0));
      expect(overridden[4].weeksFromPrevious, 1);
      expect(overridden[4].isOverridden, isFalse);
    });

    test('preserves earlier overrides when adjusting a later index and clears later overrides when adjusting an earlier index', () {
      final episodes = [
        _episode(id: '1', number: 1),
        _episode(id: '2', number: 2),
        _episode(id: '3', number: 3),
        _episode(id: '4', number: 4),
      ];
      final initial = computeReleaseDateSchedule(
        orderedEpisodes: episodes,
        baseDateTime: DateTime(2026, 1, 4, 18, 0),
        incremental: true,
      );

      final firstOverride = overrideScheduledDateAt(
        schedule: initial,
        index: 1,
        newDateTime: DateTime(2026, 1, 18, 18, 0),
      );
      final secondOverride = overrideScheduledDateAt(
        schedule: firstOverride,
        index: 3,
        newDateTime: DateTime(2026, 2, 8, 20, 0),
      );

      expect(secondOverride[1].isOverridden, isTrue);
      expect(secondOverride[1].scheduledDateTime, DateTime(2026, 1, 18, 18, 0));
      expect(secondOverride[2].isOverridden, isFalse);
      expect(secondOverride[3].isOverridden, isTrue);
      expect(secondOverride[3].scheduledDateTime, DateTime(2026, 2, 8, 20, 0));

      // Adjusting index 0 recalculates index 1..3 and clears their override flags.
      final rootOverride = overrideScheduledDateAt(
        schedule: secondOverride,
        index: 0,
        newDateTime: DateTime(2026, 2, 1, 18, 0),
      );

      expect(rootOverride[0].isOverridden, isTrue);
      expect(rootOverride[0].weeksFromPrevious, isNull);
      expect(rootOverride[1].isOverridden, isFalse);
      expect(rootOverride[3].isOverridden, isFalse);
      expect(rootOverride[3].scheduledDateTime, DateTime(2026, 2, 22, 18, 0));
    });

    test('throws RangeError when index is out of bounds', () {
      final schedule = computeReleaseDateSchedule(
        orderedEpisodes: [_episode(id: '1', number: 1)],
        baseDateTime: DateTime(2026, 1, 4, 18, 0),
        incremental: true,
      );

      expect(
        () => overrideScheduledDateAt(
          schedule: schedule,
          index: -1,
          newDateTime: DateTime(2026, 1, 5, 18, 0),
        ),
        throwsRangeError,
      );
      expect(
        () => overrideScheduledDateAt(
          schedule: schedule,
          index: 1,
          newDateTime: DateTime(2026, 1, 5, 18, 0),
        ),
        throwsRangeError,
      );
      expect(
        () => overrideScheduledDateAt(
          schedule: const [],
          index: 0,
          newDateTime: DateTime(2026, 1, 5, 18, 0),
        ),
        throwsRangeError,
      );
    });
  });
}
