import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';
import 'package:shikkanime_admin/viewmodels/tracked_show_list_view_model.dart';

/// Dialog editing the optional label of an existing tracked show.
class EditTrackedShowDialog extends StatefulWidget {
  /// Creates a dialog editing the label of [show] using [viewModel], with an optional widget [key].
  const EditTrackedShowDialog({
    super.key,
    required this.show,
    required this.viewModel,
  });

  /// Tracked show being edited.
  final TrackedShowModel show;

  /// ViewModel executing the update request.
  final TrackedShowListViewModel viewModel;

  @override
  State<EditTrackedShowDialog> createState() => _EditTrackedShowDialogState();
}

class _EditTrackedShowDialogState extends State<EditTrackedShowDialog> {
  late final _labelController = TextEditingController(
    text: widget.show.label ?? '',
  );
  bool _submitting = false;
  String? _error;

  @override
  void dispose() {
    _labelController.dispose();
    super.dispose();
  }

  /// Saves the trimmed label update and closes the dialog or displays an error.
  Future<void> _submit() async {
    final localizations = AppLocalizations.of(context)!;
    setState(() {
      _submitting = true;
      _error = null;
    });

    final trimmed = _labelController.text.trim();
    final result = await widget.viewModel.updateLabel(
      widget.show,
      trimmed.isEmpty ? null : trimmed,
    );

    if (!mounted) return;

    switch (result) {
      case ApiSuccess<TrackedShowModel>():
        Navigator.of(context).pop(true);
      case ApiFailure<TrackedShowModel>():
        setState(() {
          _submitting = false;
          _error = localizations.trackedShowActionFailed;
        });
    }
  }

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final theme = Theme.of(context);

    return AlertDialog(
      title: Text(localizations.editLabelTitle),
      content: SizedBox(
        width: 400,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              widget.show.platformId,
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _labelController,
              autofocus: true,
              enabled: !_submitting,
              decoration: InputDecoration(
                labelText: localizations.optionalLabel,
                border: const OutlineInputBorder(),
              ),
              onSubmitted: (_) => _submit(),
            ),
            if (_error != null) ...[
              const SizedBox(height: 8),
              Text(
                _error!,
                style: theme.textTheme.bodySmall?.copyWith(
                  color: theme.colorScheme.error,
                ),
              ),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: _submitting ? null : () => Navigator.of(context).pop(false),
          child: Text(localizations.cancel),
        ),
        FilledButton(
          onPressed: _submitting ? null : _submit,
          child: Text(localizations.save),
        ),
      ],
    );
  }
}
