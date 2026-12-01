import 'dart:ui' show PlatformDispatcher;

import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';

/// Label and broadcast date of one episode detail row, with its manual state.
///
/// The date is a read-only field like an artwork URL: pressing it opens the platform date and
/// time pickers, and the picked value is submitted to [onSubmit], which returns `null` on success
/// or the error message to display. A manual date also carries a badge and a release action
/// forwarded to [onReset]. When [outOfSync] is set, a warning icon reports that the automatic
/// date matches no platform release — the server never flags a pinned date, whose difference
/// with the platforms is the point of the override. Both callbacks stay disabled while
/// [enabled] is `false`.
class ReleaseDateRow extends StatefulWidget {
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

  @override
  State<ReleaseDateRow> createState() => _ReleaseDateRowState();
}

class _ReleaseDateRowState extends State<ReleaseDateRow> {
  late final TextEditingController _controller;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(
      text: formatDateTime(widget.releaseDateTime),
    );
  }

  @override
  void didUpdateWidget(ReleaseDateRow oldWidget) {
    super.didUpdateWidget(oldWidget);

    if (widget.releaseDateTime != oldWidget.releaseDateTime) {
      _controller.text = formatDateTime(widget.releaseDateTime);
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  /// Opens the platform pickers and submits the chosen date, like a typed value.
  ///
  /// The dialogs resolve their strings against the platform locale through
  /// [Localizations.override]: the application itself stays English.
  Future<void> _pickDateTime() async {
    final localizations = AppLocalizations.of(context)!;
    final locale = PlatformDispatcher.instance.locale;

    final date = await showDialog<DateTime>(
      context: context,
      builder: (context) => Localizations.override(
        context: context,
        locale: locale,
        child: DatePickerDialog(
          initialDate: widget.releaseDateTime,
          firstDate: DateTime(1900),
          lastDate: DateTime(2100),
        ),
      ),
    );

    if (date == null || !mounted) return;

    final time = await showDialog<TimeOfDay>(
      context: context,
      builder: (context) => Localizations.override(
        context: context,
        locale: locale,
        child: TimePickerDialog(
          initialTime: TimeOfDay.fromDateTime(widget.releaseDateTime),
        ),
      ),
    );

    if (time == null || !mounted) return;

    // The pickers carry minutes only: compare at that precision so an unchanged
    // date is never sent
    final current = DateTime(
      widget.releaseDateTime.year,
      widget.releaseDateTime.month,
      widget.releaseDateTime.day,
      widget.releaseDateTime.hour,
      widget.releaseDateTime.minute,
    );
    final picked = DateTime(
      date.year,
      date.month,
      date.day,
      time.hour,
      time.minute,
    );

    if (picked.isAtSameMomentAs(current)) return;

    setState(() => _saving = true);
    final error = await widget.onSubmit(picked);

    if (!mounted) return;

    setState(() => _saving = false);

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(error ?? localizations.releaseDateUpdated)),
    );
  }

  Future<void> _release() async {
    final localizations = AppLocalizations.of(context)!;
    final error = await widget.onReset();

    if (!mounted) return;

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
              widget.label,
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
          ),
          Expanded(
            child: Row(
              children: [
                if (widget.manual) ...[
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
                if (widget.outOfSync) ...[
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
                  child: TextField(
                    controller: _controller,
                    readOnly: true,
                    enabled: widget.enabled && !_saving,
                    style: theme.textTheme.bodySmall,
                    decoration: InputDecoration(
                      isDense: true,
                      border: const OutlineInputBorder(),
                      contentPadding: const EdgeInsets.symmetric(
                        horizontal: 8,
                        vertical: 6,
                      ),
                    ),
                    onTap: widget.enabled ? _pickDateTime : null,
                  ),
                ),
                if (widget.manual)
                  IconButton(
                    onPressed: widget.enabled ? _release : null,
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
