import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';

/// Label and broadcast date of one episode detail row, with its manual state.
///
/// The date is edited through the platform date and time pickers: picking a new value forwards
/// it to [onSubmit], which returns `null` on success or the error message to display. A manual
/// date also carries a badge and a release action forwarded to [onReset], like a manual artwork.
/// When [outOfSync] is set, a warning icon reports that the pinned date matches no platform
/// release anymore. Both callbacks stay disabled while [enabled] is `false`.
class ReleaseDateRow extends StatelessWidget {
  const ReleaseDateRow({
    super.key,
    required this.label,
    required this.releaseDateTime,
    required this.manual,
    required this.outOfSync,
    required this.enabled,
    required this.onSubmit,
    required this.onReset,
  });

  final String label;
  final DateTime releaseDateTime;
  final bool manual;
  final bool outOfSync;
  final bool enabled;

  /// Pins a new broadcast date; returns `null` on success or the error to display.
  final Future<String?> Function(DateTime releaseDateTime) onSubmit;

  /// Releases the manual management of the date; same result contract as [onSubmit].
  final Future<String?> Function() onReset;

  Future<void> _pickAndSubmit(BuildContext context) async {
    final localizations = AppLocalizations.of(context)!;

    final date = await showDatePicker(
      context: context,
      initialDate: releaseDateTime,
      firstDate: DateTime(1900),
      lastDate: DateTime(2100),
    );

    if (date == null || !context.mounted) return;

    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(releaseDateTime),
    );

    if (time == null || !context.mounted) return;

    final picked = DateTime(
      date.year,
      date.month,
      date.day,
      time.hour,
      time.minute,
    );

    // The pickers carry minutes only: compare at that precision so an unchanged
    // date is never sent
    final current = DateTime(
      releaseDateTime.year,
      releaseDateTime.month,
      releaseDateTime.day,
      releaseDateTime.hour,
      releaseDateTime.minute,
    );

    if (picked.isAtSameMomentAs(current)) return;

    final error = await onSubmit(picked);

    if (!context.mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(error ?? localizations.releaseDateUpdated)),
    );
  }

  Future<void> _release(BuildContext context) async {
    final localizations = AppLocalizations.of(context)!;
    final error = await onReset();

    if (!context.mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(error ?? localizations.releaseDateReleased)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;

    return Padding(
      padding: const EdgeInsets.only(bottom: 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 140,
            child: Text(
              label,
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
          Expanded(
            child: Row(
              children: [
                if (manual) ...[
                  Tooltip(
                    message: localizations.manualReleaseDate,
                    child: Icon(
                      Icons.edit,
                      size: 14,
                      color: theme.colorScheme.primary,
                    ),
                  ),
                  const SizedBox(width: 6),
                ],
                if (outOfSync) ...[
                  Tooltip(
                    message: localizations.releaseDateOutOfSync,
                    child: Icon(
                      Icons.warning_amber,
                      size: 14,
                      color: theme.colorScheme.error,
                    ),
                  ),
                  const SizedBox(width: 6),
                ],
                Expanded(
                  child: Text(
                    formatDateTime(releaseDateTime),
                    style: theme.textTheme.bodySmall,
                  ),
                ),
                IconButton(
                  onPressed: enabled ? () => _pickAndSubmit(context) : null,
                  tooltip: localizations.editReleaseDate,
                  icon: const Icon(Icons.edit_calendar),
                  visualDensity: VisualDensity.compact,
                ),
                if (manual)
                  IconButton(
                    onPressed: enabled ? () => _release(context) : null,
                    tooltip: localizations.releaseDateOverride,
                    icon: const Icon(Icons.undo),
                    visualDensity: VisualDensity.compact,
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
