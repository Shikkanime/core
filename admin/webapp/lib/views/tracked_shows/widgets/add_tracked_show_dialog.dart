import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';
import 'package:shikkanime_admin/viewmodels/tracked_show_list_view_model.dart';

/// Multi-field dialog registering a new Prime Video show to track.
class AddTrackedShowDialog extends StatefulWidget {
  /// Creates a dialog backed by [viewModel] to register a tracked show, with an optional widget [key].
  const AddTrackedShowDialog({super.key, required this.viewModel});

  /// ViewModel executing the creation request.
  final TrackedShowListViewModel viewModel;

  @override
  State<AddTrackedShowDialog> createState() => _AddTrackedShowDialogState();
}

class _AddTrackedShowDialogState extends State<AddTrackedShowDialog> {
  final _formKey = GlobalKey<FormState>();
  final _idController = TextEditingController();
  final _labelController = TextEditingController();
  bool _enabled = true;
  bool _submitting = false;
  String? _error;

  @override
  void dispose() {
    _idController.dispose();
    _labelController.dispose();
    super.dispose();
  }

  /// Validates the form, creates the tracked show, and closes the dialog or displays an error.
  Future<void> _submit() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;

    final localizations = AppLocalizations.of(context)!;
    setState(() {
      _submitting = true;
      _error = null;
    });

    final label = _labelController.text.trim();
    final result = await widget.viewModel.createShow(
      platform: Platform.PRIME_VIDEO,
      platformId: _idController.text.trim(),
      label: label.isEmpty ? null : label,
      enabled: _enabled,
    );

    if (!mounted) return;

    switch (result) {
      case ApiSuccess<TrackedShowModel>():
        Navigator.of(context).pop(true);
      case ApiFailure<TrackedShowModel>(:final statusCode):
        setState(() {
          _submitting = false;
          _error = switch (statusCode) {
            409 => localizations.trackedShowDuplicate,
            400 => localizations.trackedShowInvalid,
            _ => localizations.trackedShowActionFailed,
          };
        });
    }
  }

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final theme = Theme.of(context);

    return AlertDialog(
      title: Text(localizations.addTrackedShowTitle),
      content: SizedBox(
        width: 440,
        child: Form(
          key: _formKey,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              TextFormField(
                controller: _idController,
                autofocus: true,
                enabled: !_submitting,
                decoration: InputDecoration(
                  labelText: localizations.primeVideoIdOrUrl,
                  hintText: localizations.primeVideoIdOrUrlHint,
                  border: const OutlineInputBorder(),
                ),
                validator: (value) {
                  if (value == null || value.trim().isEmpty) {
                    return localizations.primeVideoIdRequired;
                  }
                  return null;
                },
                onFieldSubmitted: (_) => _submit(),
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _labelController,
                enabled: !_submitting,
                decoration: InputDecoration(
                  labelText: localizations.optionalLabel,
                  border: const OutlineInputBorder(),
                ),
                onFieldSubmitted: (_) => _submit(),
              ),
              const SizedBox(height: 12),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(localizations.enabled),
                value: _enabled,
                onChanged: _submitting
                    ? null
                    : (value) => setState(() => _enabled = value),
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
