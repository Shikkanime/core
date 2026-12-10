import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/core/widgets/date_time_picker.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/enums/episode_type.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_dialog.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_preview_list.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_preview_row.dart';

LatestEpisodeModel _episode({
  required String id,
  required int number,
  String animeId = 'anime-1',
  String animeTitle = 'Frieren',
  int season = 1,
  String? title,
  DateTime? releaseDateTime,
}) => LatestEpisodeModel(
  id,
  animeId,
  animeTitle,
  season,
  EpisodeType.EPISODE,
  number,
  releaseDateTime ?? DateTime(2026, 1, 1, 18, 0),
  title ?? 'Episode $number',
  1,
  1,
);

void main() {
  Future<void> configureWideSurface(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);
  }

  Future<void> openDialog(
    WidgetTester tester, {
    required List<LatestEpisodeModel> episodes,
    required Future<String?> Function(Map<String, DateTime> updates) onSubmit,
    required DateTimePickerCallback pickDateTime,
    required ValueChanged<bool?> onResult,
  }) async {
    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: const [
          ...GlobalMaterialLocalizations.delegates,
          ...AppLocalizations.localizationsDelegates,
        ],
        supportedLocales: AppLocalizations.supportedLocales,
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () async {
                final result = await showDialog<bool>(
                  context: context,
                  builder: (_) => BulkReleaseDateDialog(
                    episodes: episodes,
                    onSubmit: onSubmit,
                    pickDateTime: pickDateTime,
                  ),
                );
                onResult(result);
              },
              child: const Text('Open'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Open'));
    await tester.pumpAndSettle();
  }

  testWidgets(
    'disables Save until base date is chosen and hides preview when not incremental',
    (tester) async {
      await configureWideSurface(tester);
      final baseDate = DateTime(2026, 2, 1, 20, 0);

      await openDialog(
        tester,
        episodes: [
          _episode(id: 'ep-1', number: 1),
          _episode(id: 'ep-2', number: 2),
        ],
        onSubmit: (_) async => null,
        pickDateTime: (_, {required initialDateTime}) async => baseDate,
        onResult: (_) {},
      );

      final saveButton = find.widgetWithText(FilledButton, 'Save');
      expect(tester.widget<FilledButton>(saveButton).onPressed, isNull);
      expect(find.byType(BulkReleaseDatePreviewList), findsNothing);

      // Picking a base date enables Save, but preview stays hidden while incremental is unchecked.
      await tester.tap(find.text('Select date and time'));
      await tester.pumpAndSettle();

      expect(tester.widget<FilledButton>(saveButton).onPressed, isNotNull);
      expect(find.text(formatDateTime(baseDate)), findsOneWidget);
      expect(find.byType(BulkReleaseDatePreviewList), findsNothing);
    },
  );

  testWidgets(
    'shows sorted preview panel with gap badges when base date and incremental are set',
    (tester) async {
      await configureWideSurface(tester);
      final baseDate = DateTime(2026, 2, 1, 20, 0);

      await openDialog(
        tester,
        episodes: [
          _episode(id: 'ep-4', number: 4),
          _episode(id: 'ep-1', number: 1),
          _episode(id: 'ep-2', number: 2),
        ],
        onSubmit: (_) async => null,
        pickDateTime: (_, {required initialDateTime}) async => baseDate,
        onResult: (_) {},
      );

      await tester.tap(find.text('Select date and time'));
      await tester.pumpAndSettle();

      await tester.tap(find.byType(CheckboxListTile));
      await tester.pumpAndSettle();

      expect(find.byType(BulkReleaseDatePreviewList), findsOneWidget);
      expect(find.text('Scheduled dates'), findsOneWidget);
      expect(find.text('+2w'), findsOneWidget);

      final rows = tester
          .widgetList<BulkReleaseDatePreviewRow>(
            find.byType(BulkReleaseDatePreviewRow),
          )
          .toList();
      expect(rows.map((r) => r.entry.episode.id).toList(), [
        'ep-1',
        'ep-2',
        'ep-4',
      ]);
      expect(rows[0].entry.scheduledDateTime, DateTime(2026, 2, 1, 20, 0));
      expect(rows[1].entry.scheduledDateTime, DateTime(2026, 2, 8, 20, 0));
      expect(rows[2].entry.scheduledDateTime, DateTime(2026, 2, 22, 20, 0));
    },
  );

  testWidgets(
    'editing an episode cascades to following episodes only and reset restores computed dates',
    (tester) async {
      await configureWideSurface(tester);
      final pickedValues = <DateTime>[
        DateTime(2026, 2, 1, 20, 0), // Base date
        DateTime(2026, 2, 10, 21, 30), // Override for ep-2
      ];
      var pickIndex = 0;

      await openDialog(
        tester,
        episodes: [
          _episode(id: 'ep-1', number: 1),
          _episode(id: 'ep-2', number: 2),
          _episode(id: 'ep-4', number: 4),
        ],
        onSubmit: (_) async => null,
        pickDateTime: (_, {required initialDateTime}) async =>
            pickedValues[pickIndex++],
        onResult: (_) {},
      );

      await tester.tap(find.text('Select date and time'));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(CheckboxListTile));
      await tester.pumpAndSettle();

      expect(find.text('Reset adjustments'), findsNothing);

      // Edit the second episode (ep-2) in the preview list.
      final secondRow = find.byType(BulkReleaseDatePreviewRow).at(1);
      await tester.tap(
        find.descendant(of: secondRow, matching: find.byType(OutlinedButton)),
      );
      await tester.pumpAndSettle();

      // ep-1 unchanged, ep-2 overridden, ep-4 cascaded with +2w gap from ep-2.
      var rows = tester
          .widgetList<BulkReleaseDatePreviewRow>(
            find.byType(BulkReleaseDatePreviewRow),
          )
          .toList();
      expect(rows[0].entry.scheduledDateTime, DateTime(2026, 2, 1, 20, 0));
      expect(rows[0].entry.isOverridden, isFalse);
      expect(rows[1].entry.scheduledDateTime, DateTime(2026, 2, 10, 21, 30));
      expect(rows[1].entry.isOverridden, isTrue);
      expect(rows[2].entry.scheduledDateTime, DateTime(2026, 2, 24, 21, 30));
      expect(rows[2].entry.isOverridden, isFalse);

      expect(find.text('Reset adjustments'), findsOneWidget);
      expect(find.byIcon(Icons.edit), findsOneWidget);

      // Resetting adjustments restores the originally computed schedule.
      await tester.tap(find.text('Reset adjustments'));
      await tester.pumpAndSettle();

      rows = tester
          .widgetList<BulkReleaseDatePreviewRow>(
            find.byType(BulkReleaseDatePreviewRow),
          )
          .toList();
      expect(rows[0].entry.scheduledDateTime, DateTime(2026, 2, 1, 20, 0));
      expect(rows[1].entry.scheduledDateTime, DateTime(2026, 2, 8, 20, 0));
      expect(rows[2].entry.scheduledDateTime, DateTime(2026, 2, 22, 20, 0));
      expect(find.text('Reset adjustments'), findsNothing);
      expect(find.byIcon(Icons.edit), findsNothing);
    },
  );

  testWidgets('submits expected updates map and closes dialog with true', (
    tester,
  ) async {
    await configureWideSurface(tester);
    Map<String, DateTime>? submittedUpdates;
    bool? dialogResult;
    final pickedValues = <DateTime>[
      DateTime(2026, 2, 1, 20, 0),
      DateTime(2026, 2, 10, 21, 30),
    ];
    var pickIndex = 0;

    await openDialog(
      tester,
      episodes: [
        _episode(id: 'ep-4', number: 4),
        _episode(id: 'ep-1', number: 1),
        _episode(id: 'ep-2', number: 2),
      ],
      onSubmit: (updates) async {
        submittedUpdates = updates;
        return null;
      },
      pickDateTime: (_, {required initialDateTime}) async =>
          pickedValues[pickIndex++],
      onResult: (result) => dialogResult = result,
    );

    await tester.tap(find.text('Select date and time'));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(CheckboxListTile));
    await tester.pumpAndSettle();

    final secondRow = find.byType(BulkReleaseDatePreviewRow).at(1);
    await tester.tap(
      find.descendant(of: secondRow, matching: find.byType(OutlinedButton)),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.widgetWithText(FilledButton, 'Save'));
    await tester.pumpAndSettle();

    expect(find.byType(BulkReleaseDateDialog), findsNothing);
    expect(dialogResult, isTrue);
    expect(submittedUpdates, {
      'ep-1': DateTime(2026, 2, 1, 20, 0),
      'ep-2': DateTime(2026, 2, 10, 21, 30),
      'ep-4': DateTime(2026, 2, 24, 21, 30),
    });
  });

  testWidgets('displays error and stays open when submission fails', (
    tester,
  ) async {
    await configureWideSurface(tester);
    bool? dialogResult;

    await openDialog(
      tester,
      episodes: [_episode(id: 'ep-1', number: 1)],
      onSubmit: (_) async => 'Database unavailable',
      pickDateTime: (_, {required initialDateTime}) async =>
          DateTime(2026, 2, 1, 20, 0),
      onResult: (result) => dialogResult = result,
    );

    await tester.tap(find.text('Select date and time'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'Save'));
    await tester.pumpAndSettle();

    expect(find.byType(BulkReleaseDateDialog), findsOneWidget);
    expect(find.text('Database unavailable'), findsOneWidget);
    expect(dialogResult, isNull);
  });

  testWidgets('Cancel closes dialog without invoking onSubmit', (tester) async {
    await configureWideSurface(tester);
    var submitted = false;
    bool? dialogResult;

    await openDialog(
      tester,
      episodes: [_episode(id: 'ep-1', number: 1)],
      onSubmit: (_) async {
        submitted = true;
        return null;
      },
      pickDateTime: (_, {required initialDateTime}) async =>
          DateTime(2026, 2, 1, 20, 0),
      onResult: (result) => dialogResult = result,
    );

    await tester.tap(find.widgetWithText(TextButton, 'Cancel'));
    await tester.pumpAndSettle();

    expect(find.byType(BulkReleaseDateDialog), findsNothing);
    expect(submitted, isFalse);
    expect(dialogResult, isFalse);
  });
}
