import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';

/// Label and broadcast date of one episode detail row, with its manual state.
///
/// The date is an always-editable field like an artwork URL: Enter or a focus loss submits the
/// typed value, Escape restores the stored one, and the calendar suffix icon opens the platform
/// date and time pickers. The field reads and parses in the platform locale. A manual date also
/// carries a badge and a release action forwarded to [onReset]. When [outOfSync] is set, a
/// warning icon reports that the pinned date matches no platform release anymore. Both callbacks
/// return `null` on success or the error message to display, and stay disabled while [enabled]
/// is `false`.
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
  late final FocusNode _focusNode;
  bool _saving = false;

  DateTime get releaseDateTime => widget.releaseDateTime;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(
      text: formatDateTime(widget.releaseDateTime),
    );
    _focusNode = FocusNode()..addListener(_onFocusChange);
  }

  @override
  void didUpdateWidget(ReleaseDateRow oldWidget) {
    super.didUpdateWidget(oldWidget);

    if (widget.releaseDateTime != oldWidget.releaseDateTime &&
        !_focusNode.hasFocus) {
      _controller.text = formatDateTime(widget.releaseDateTime);
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    _focusNode.dispose();
    super.dispose();
  }

  /// Submits the field when it loses focus, like Enter does.
  void _onFocusChange() {
    if (!_focusNode.hasFocus) _save();
  }

  /// Restores the stored date and leaves the field.
  void _revert() {
    _controller.text = formatDateTime(widget.releaseDateTime);
    _focusNode.unfocus();
  }

  Future<void> _save() async {
    final localizations = AppLocalizations.of(context)!;

    if (_saving) return;

    if (_controller.text.trim().isEmpty) {
      _revert();
      return;
    }

    final picked = parseDateTime(_controller.text);

    if (picked == null) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(localizations.invalidReleaseDate)));
      _revert();
      return;
    }

    // The field reads at minute precision: compare at that precision so an unchanged
    // date is never sent
    final current = DateTime(
      widget.releaseDateTime.year,
      widget.releaseDateTime.month,
      widget.releaseDateTime.day,
      widget.releaseDateTime.hour,
      widget.releaseDateTime.minute,
    );
    final candidate = DateTime(
      picked.year,
      picked.month,
      picked.day,
      picked.hour,
      picked.minute,
    );

    if (candidate.isAtSameMomentAs(current)) return;

    setState(() => _saving = true);
    final error = await widget.onSubmit(candidate);

    if (!mounted) return;

    setState(() => _saving = false);

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(error ?? localizations.releaseDateUpdated)),
    );
  }

  /// Opens the platform pickers and writes the chosen date into the field, like a typed value.
  Future<void> _pickDateTime() async {
    final date = await showDatePicker(
      context: context,
      initialDate: releaseDateTime,
      firstDate: DateTime(1900),
      lastDate: DateTime(2100),
    );

    if (date == null || !mounted) return;

    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(releaseDateTime),
    );

    if (time == null || !mounted) return;

    _controller.text = formatDateTime(
      DateTime(date.year, date.month, date.day, time.hour, time.minute),
    );
    await _save();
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
                  child: CallbackShortcuts(
                    bindings: {
                      const SingleActivator(LogicalKeyboardKey.escape): _revert,
                    },
                    child: TextField(
                      controller: _controller,
                      focusNode: _focusNode,
                      enabled: widget.enabled && !_saving,
                      style: theme.textTheme.bodySmall,
                      decoration: InputDecoration(
                        isDense: true,
                        border: const OutlineInputBorder(),
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 6,
                        ),
                        suffixIcon: IconButton(
                          onPressed: widget.enabled ? _pickDateTime : null,
                          tooltip: localizations.editReleaseDate,
                          icon: const Icon(Icons.edit_calendar),
                          visualDensity: VisualDensity.compact,
                        ),
                      ),
                      onSubmitted: (_) {
                        _save();
                        _focusNode.unfocus();
                      },
                    ),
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
