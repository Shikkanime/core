import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/episodes/release_date_scheduler.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_preview_row.dart';

/// Scrollable preview list of scheduled release dates inside the bulk edit modal.
///
/// Pairs a header bar—including a reset button whenever at least one manual override exists—with
/// one [BulkReleaseDatePreviewRow] per scheduled episode.
class BulkReleaseDatePreviewList extends StatelessWidget {
  /// Creates a preview list for [schedule] with [hasManualOverrides], [enabled], [onEditEpisodeDate], [onResetOverrides], and an optional widget [key].
  const BulkReleaseDatePreviewList({
    super.key,
    required this.schedule,
    required this.hasManualOverrides,
    required this.enabled,
    required this.onEditEpisodeDate,
    required this.onResetOverrides,
  });

  /// Ordered release schedule displayed in the preview pane.
  final List<ScheduledEpisodeRelease> schedule;

  /// Whether at least one entry in [schedule] has a manual date override.
  final bool hasManualOverrides;

  /// Whether row edit controls and the reset button are interactive.
  final bool enabled;

  /// Invoked when the administrator chooses to override the date of [entry] at [index].
  final void Function(int index, ScheduledEpisodeRelease entry)
  onEditEpisodeDate;

  /// Invoked when the administrator resets all manual overrides back to the computed cadence.
  final VoidCallback onResetOverrides;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
          child: Row(
            children: [
              Expanded(
                child: Text(
                  localizations.releaseDatePreview,
                  style: theme.textTheme.titleSmall,
                ),
              ),
              if (hasManualOverrides)
                TextButton.icon(
                  onPressed: enabled ? onResetOverrides : null,
                  icon: const Icon(Icons.restart_alt, size: 18),
                  label: Text(localizations.resetAdjustments),
                ),
            ],
          ),
        ),
        const Divider(height: 1),
        Expanded(
          child: ListView.separated(
            itemCount: schedule.length,
            separatorBuilder: (context, index) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final entry = schedule[index];
              return BulkReleaseDatePreviewRow(
                entry: entry,
                enabled: enabled,
                onEditDate: () => onEditEpisodeDate(index, entry),
              );
            },
          ),
        ),
      ],
    );
  }
}
