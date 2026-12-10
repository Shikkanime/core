import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';
import 'package:shikkanime_admin/viewmodels/bulk_release_date_dialog_view_model.dart';

LatestEpisodeModel _episode(String id, int number) => LatestEpisodeModel(
  id,
  'anime-1',
  'Frieren',
  1,
  EpisodeType.EPISODE,
  number,
  DateTime(2026, 1, 1, 18),
  'Episode $number',
  1,
  1,
);

void main() {
  group('BulkReleaseDateDialogViewModel', () {
    test('starts with sorted episodes and empty schedule', () {
      final viewModel = BulkReleaseDateDialogViewModel([
        _episode('ep-3', 3),
        _episode('ep-1', 1),
        _episode('ep-2', 2),
      ]);

      expect(viewModel.orderedEpisodes.map((e) => e.id).toList(), [
        'ep-1',
        'ep-2',
        'ep-3',
      ]);
      expect(viewModel.baseDateTime, isNull);
      expect(viewModel.isIncremental, isFalse);
      expect(viewModel.schedule, isEmpty);
      expect(viewModel.showPreview, isFalse);
      expect(viewModel.hasManualOverrides, isFalse);
      expect(viewModel.canSubmit, isFalse);
      expect(viewModel.isSubmitting, isFalse);
      expect(viewModel.error, isNull);
    });

    test(
      'sets base date truncated to minute and updates non-incremental schedule',
      () {
        final viewModel = BulkReleaseDateDialogViewModel([
          _episode('ep-1', 1),
          _episode('ep-2', 2),
        ]);

        viewModel.setBaseDateTime(DateTime(2026, 4, 5, 18, 30, 45));

        expect(viewModel.baseDateTime, DateTime(2026, 4, 5, 18, 30));
        expect(viewModel.canSubmit, isTrue);
        expect(viewModel.showPreview, isFalse);
        expect(viewModel.schedule, hasLength(2));
        expect(viewModel.schedule.map((e) => e.scheduledDateTime).toList(), [
          DateTime(2026, 4, 5, 18, 30),
          DateTime(2026, 4, 5, 18, 30),
        ]);
      },
    );

    test('toggles incremental mode and drives showPreview', () {
      final viewModel = BulkReleaseDateDialogViewModel([
        _episode('ep-1', 1),
        _episode('ep-2', 2),
        _episode('ep-4', 4),
      ]);

      viewModel.setIncremental(true);
      expect(viewModel.isIncremental, isTrue);
      expect(viewModel.showPreview, isFalse);
      expect(viewModel.schedule, isEmpty);

      viewModel.setBaseDateTime(DateTime(2026, 1, 4, 18, 0));
      expect(viewModel.showPreview, isTrue);
      expect(viewModel.schedule.map((e) => e.scheduledDateTime).toList(), [
        DateTime(2026, 1, 4, 18, 0),
        DateTime(2026, 1, 11, 18, 0),
        DateTime(2026, 1, 25, 18, 0),
      ]);

      viewModel.setIncremental(false);
      expect(viewModel.showPreview, isFalse);
      expect(viewModel.schedule.map((e) => e.scheduledDateTime).toList(), [
        DateTime(2026, 1, 4, 18, 0),
        DateTime(2026, 1, 4, 18, 0),
        DateTime(2026, 1, 4, 18, 0),
      ]);
    });

    test('overriding an index cascades only following items and resets on base date change or resetOverrides', () {
      final viewModel = BulkReleaseDateDialogViewModel([
        _episode('ep-1', 1),
        _episode('ep-2', 2),
        _episode('ep-3', 3),
      ]);
      viewModel.setIncremental(true);
      viewModel.setBaseDateTime(DateTime(2026, 1, 4, 18, 0));

      viewModel.overrideEpisodeDate(1, DateTime(2026, 1, 18, 19, 0));

      expect(viewModel.hasManualOverrides, isTrue);
      expect(
        viewModel.schedule[0].scheduledDateTime,
        DateTime(2026, 1, 4, 18, 0),
      );
      expect(viewModel.schedule[0].isOverridden, isFalse);
      expect(
        viewModel.schedule[1].scheduledDateTime,
        DateTime(2026, 1, 18, 19, 0),
      );
      expect(viewModel.schedule[1].isOverridden, isTrue);
      expect(
        viewModel.schedule[2].scheduledDateTime,
        DateTime(2026, 1, 25, 19, 0),
      );
      expect(viewModel.schedule[2].isOverridden, isFalse);

      viewModel.resetOverrides();
      expect(viewModel.hasManualOverrides, isFalse);
      expect(
        viewModel.schedule[1].scheduledDateTime,
        DateTime(2026, 1, 11, 18, 0),
      );
      expect(
        viewModel.schedule[2].scheduledDateTime,
        DateTime(2026, 1, 18, 18, 0),
      );

      // Changing base date also resets overrides.
      viewModel.overrideEpisodeDate(1, DateTime(2026, 1, 20, 18, 0));
      expect(viewModel.hasManualOverrides, isTrue);

      viewModel.setBaseDateTime(DateTime(2026, 2, 1, 18, 0));
      expect(viewModel.hasManualOverrides, isFalse);
      expect(viewModel.schedule.map((e) => e.scheduledDateTime).toList(), [
        DateTime(2026, 2, 1, 18, 0),
        DateTime(2026, 2, 8, 18, 0),
        DateTime(2026, 2, 15, 18, 0),
      ]);
    });

    test('builds the updates map from the current schedule', () {
      final viewModel = BulkReleaseDateDialogViewModel([
        _episode('ep-1', 1),
        _episode('ep-2', 2),
      ]);
      viewModel.setIncremental(true);
      viewModel.setBaseDateTime(DateTime(2026, 1, 4, 18, 0));
      viewModel.overrideEpisodeDate(1, DateTime(2026, 1, 18, 20, 0));

      expect(viewModel.buildUpdatesMap(), {
        'ep-1': DateTime(2026, 1, 4, 18, 0),
        'ep-2': DateTime(2026, 1, 18, 20, 0),
      });
    });

    test('submits successfully and tracks loading state', () async {
      final viewModel = BulkReleaseDateDialogViewModel([
        _episode('ep-1', 1),
        _episode('ep-2', 2),
      ]);
      viewModel.setIncremental(true);
      viewModel.setBaseDateTime(DateTime(2026, 1, 4, 18, 0));

      Map<String, DateTime>? sentUpdates;
      final completer = Completer<String?>();

      final future = viewModel.submit((updates) {
        sentUpdates = updates;
        return completer.future;
      });

      expect(viewModel.isSubmitting, isTrue);
      expect(viewModel.canSubmit, isFalse);

      completer.complete(null);
      final succeeded = await future;

      expect(succeeded, isTrue);
      expect(viewModel.isSubmitting, isFalse);
      expect(viewModel.error, isNull);
      expect(sentUpdates, {
        'ep-1': DateTime(2026, 1, 4, 18, 0),
        'ep-2': DateTime(2026, 1, 11, 18, 0),
      });
    });

    test(
      'records error on submission failure and clears it on next edit',
      () async {
        final viewModel = BulkReleaseDateDialogViewModel([_episode('ep-1', 1)]);
        viewModel.setBaseDateTime(DateTime(2026, 1, 4, 18, 0));

        final succeeded = await viewModel.submit((_) async => 'Server error');

        expect(succeeded, isFalse);
        expect(viewModel.isSubmitting, isFalse);
        expect(viewModel.error, 'Server error');

        viewModel.setIncremental(true);
        expect(viewModel.error, isNull);
      },
    );

    test(
      'refuses submission when base date is missing or episodes are empty',
      () async {
        var called = false;
        final noDate = BulkReleaseDateDialogViewModel([_episode('ep-1', 1)]);
        expect(
          await noDate.submit((_) async {
            called = true;
            return null;
          }),
          isFalse,
        );
        expect(called, isFalse);

        final empty = BulkReleaseDateDialogViewModel(const []);
        empty.setBaseDateTime(DateTime(2026, 1, 4, 18, 0));
        expect(empty.canSubmit, isFalse);
        expect(
          await empty.submit((_) async {
            called = true;
            return null;
          }),
          isFalse,
        );
        expect(called, isFalse);
      },
    );
  });
}
