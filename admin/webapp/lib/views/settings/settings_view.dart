import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/core/settings/response_format.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';

/// Screen selecting the wire format used by the administration API client.
class SettingsView extends StatelessWidget {
  /// Creates the settings screen with an optional widget [key].
  const SettingsView({super.key});

  /// Returns the localized display label for [format] using [localizations].
  String _label(AppLocalizations localizations, ResponseFormat format) =>
      switch (format) {
        ResponseFormat.json => localizations.formatJson,
        ResponseFormat.protobuf => localizations.formatProtobuf,
        ResponseFormat.cbor => localizations.formatCbor,
      };

  /// Returns the localized description for [format] using [localizations].
  String _description(AppLocalizations localizations, ResponseFormat format) =>
      switch (format) {
        ResponseFormat.json => localizations.formatJsonDescription,
        ResponseFormat.protobuf => localizations.formatProtobufDescription,
        ResponseFormat.cbor => localizations.formatCborDescription,
      };

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final viewModel = context.watch<SettingsViewModel>();

    return Scaffold(
      appBar: AppBar(title: Text(localizations.settings)),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text(localizations.requestFormat, style: theme.textTheme.titleLarge),
          const SizedBox(height: 8),
          Text(
            localizations.requestFormatDescription,
            style: theme.textTheme.bodyMedium,
          ),
          const SizedBox(height: 16),
          SegmentedButton<ResponseFormat>(
            segments: [
              for (final format in ResponseFormat.values)
                ButtonSegment<ResponseFormat>(
                  value: format,
                  label: Text(_label(localizations, format)),
                ),
            ],
            selected: {viewModel.format},
            showSelectedIcon: false,
            onSelectionChanged: (selection) =>
                viewModel.select(selection.single),
          ),
          const SizedBox(height: 16),
          Text(
            _description(localizations, viewModel.format),
            style: theme.textTheme.bodyMedium,
          ),
          const SizedBox(height: 12),
          Text(
            localizations.formatAppliedOnNextRequest,
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}
