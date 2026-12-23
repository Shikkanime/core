import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/core/episodes/release_date_scheduler.dart';
import 'package:shikkanime_admin/core/format/formatters.dart';
import 'package:shikkanime_admin/core/widgets/date_time_picker.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';
import 'package:shikkanime_admin/viewmodels/bulk_release_date_dialog_view_model.dart';
import 'package:shikkanime_admin/views/episodes/widgets/bulk_release_date_preview_list.dart';

/// Modal dialog for updating the broadcast dates of several selected episodes at once.
///
/// Hosts a scoped [BulkReleaseDateDialogViewModel] so administrators can choose a start timestamp,
/// optionally enable incremental weekly scheduling with gap awareness, inspect and manually adjust
/// individual scheduled dates in a preview panel, and submit the resulting updates atomically.
class BulkReleaseDateDialog extends StatelessWidget {
  /// Creates a bulk release date modal for [episodes] using [onSubmit] and [pickDateTime], with an optional widget [key].
  const BulkReleaseDateDialog({
    super.key,
    required this.episodes,
    required this.onSubmit,
    this.pickDateTime = pickPlatformDateTime,
  });

  /// Episodes selected by the administrator for bulk broadcast date editing.
  final List<LatestEpisodeModel> episodes;

  /// Submits the episode-id-to-timestamp map; returns `null` on success or an error message.
  final Future<String?> Function(Map<String, DateTime> updates) onSubmit;

  /// Picker used to select the start timestamp and any per-episode manual overrides.
  final DateTimePickerCallback pickDateTime;

  @override
  Widget build(BuildContext context) => ChangeNotifierProvider(
    create: (_) => BulkReleaseDateDialogViewModel(episodes),
    child: _BulkReleaseDateDialogContent(
      onSubmit: onSubmit,
      pickDateTime: pickDateTime,
    ),
  );
}

class _BulkReleaseDateDialogContent extends StatelessWidget {
  const _BulkReleaseDateDialogContent({
    required this.onSubmit,
    required this.pickDateTime,
  });

  final Future<String?> Function(Map<String, DateTime> updates) onSubmit;
  final DateTimePickerCallback pickDateTime;

  /// Opens the date-time picker to choose the starting timestamp for [viewModel] in [context].
  Future<void> _pickBaseDateTime(
    BuildContext context,
    BulkReleaseDateDialogViewModel viewModel,
  ) async {
    final initialDateTime =
        viewModel.baseDateTime ??
        (viewModel.orderedEpisodes.isNotEmpty
            ? viewModel.orderedEpisodes.first.releaseDateTime
            : DateTime.now());
    final picked = await pickDateTime(
      context,
      initialDateTime: initialDateTime,
    );

    if (picked != null && context.mounted) {
      viewModel.setBaseDateTime(picked);
    }
  }

  /// Opens the date-time picker in [context] to override [entry] at [index] in [viewModel].
  Future<void> _pickEpisodeDateTime(
    BuildContext context,
    BulkReleaseDateDialogViewModel viewModel,
    int index,
    ScheduledEpisodeRelease entry,
  ) async {
    final picked = await pickDateTime(
      context,
      initialDateTime: entry.scheduledDateTime,
    );

    if (picked != null && context.mounted) {
      viewModel.overrideEpisodeDate(index, picked);
    }
  }

  /// Submits the scheduled updates from [viewModel] and closes the dialog in [context] on success.
  Future<void> _submit(
    BuildContext context,
    BulkReleaseDateDialogViewModel viewModel,
  ) async {
    final succeeded = await viewModel.submit(onSubmit);

    if (succeeded && context.mounted) {
      Navigator.of(context).pop(true);
    }
  }

  /// Builds the modal header with title and close button using [context], [theme], [localizations], and [viewModel].
  Widget _buildHeader(
    BuildContext context,
    ThemeData theme,
    AppLocalizations localizations,
    BulkReleaseDateDialogViewModel viewModel,
  ) => Padding(
    padding: const EdgeInsets.fromLTRB(24, 16, 12, 16),
    child: Row(
      children: [
        Expanded(
          child: Text(
            localizations.bulkReleaseDatesTitle,
            style: theme.textTheme.titleLarge,
          ),
        ),
        IconButton(
          onPressed: viewModel.isSubmitting
              ? null
              : () => Navigator.of(context).pop(false),
          tooltip: localizations.cancel,
          icon: const Icon(Icons.close),
        ),
      ],
    ),
  );

  /// Builds the bulk date configuration form using [context], [theme], [localizations], and [viewModel].
  Widget _buildForm(
    BuildContext context,
    ThemeData theme,
    AppLocalizations localizations,
    BulkReleaseDateDialogViewModel viewModel,
  ) => Padding(
    padding: const EdgeInsets.all(24),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(
          localizations.selectedEpisodeCount(viewModel.orderedEpisodes.length),
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 16),
        Text(
          localizations.baseReleaseDate,
          style: theme.textTheme.labelMedium?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: viewModel.isSubmitting
              ? null
              : () => _pickBaseDateTime(context, viewModel),
          icon: const Icon(Icons.calendar_today, size: 18),
          label: Text(
            viewModel.baseDateTime != null
                ? formatDateTime(viewModel.baseDateTime!)
                : localizations.selectDateTime,
          ),
        ),
        const SizedBox(height: 16),
        CheckboxListTile(
          controlAffinity: ListTileControlAffinity.leading,
          contentPadding: EdgeInsets.zero,
          title: Text(localizations.incrementalDates),
          subtitle: Text(localizations.incrementalDatesDescription),
          value: viewModel.isIncremental,
          onChanged: viewModel.isSubmitting
              ? null
              : (value) => viewModel.setIncremental(value ?? false),
        ),
        if (viewModel.error != null) ...[
          const SizedBox(height: 12),
          Text(
            viewModel.error!,
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.error,
            ),
          ),
        ],
      ],
    ),
  );

  /// Builds the dialog action footer with cancel and save controls using [context], [localizations], and [viewModel].
  Widget _buildFooter(
    BuildContext context,
    AppLocalizations localizations,
    BulkReleaseDateDialogViewModel viewModel,
  ) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 16),
    child: Row(
      mainAxisAlignment: MainAxisAlignment.end,
      children: [
        TextButton(
          onPressed: viewModel.isSubmitting
              ? null
              : () => Navigator.of(context).pop(false),
          child: Text(localizations.cancel),
        ),
        const SizedBox(width: 8),
        FilledButton(
          onPressed: viewModel.canSubmit
              ? () => _submit(context, viewModel)
              : null,
          child: viewModel.isSubmitting
              ? const SizedBox(
                  width: 16,
                  height: 16,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : Text(localizations.save),
        ),
      ],
    ),
  );

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final localizations = AppLocalizations.of(context)!;
    final viewModel = context.watch<BulkReleaseDateDialogViewModel>();

    return Dialog(
      clipBehavior: Clip.antiAlias,
      child: LayoutBuilder(
        builder: (context, constraints) {
          final header = _buildHeader(context, theme, localizations, viewModel);
          final form = _buildForm(context, theme, localizations, viewModel);
          final footer = _buildFooter(context, localizations, viewModel);

          if (!viewModel.showPreview) {
            return ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 440),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  header,
                  const Divider(height: 1),
                  form,
                  const Divider(height: 1),
                  footer,
                ],
              ),
            );
          }

          final preview = BulkReleaseDatePreviewList(
            schedule: viewModel.schedule,
            hasManualOverrides: viewModel.hasManualOverrides,
            enabled: !viewModel.isSubmitting,
            onEditEpisodeDate: (index, entry) =>
                _pickEpisodeDateTime(context, viewModel, index, entry),
            onResetOverrides: viewModel.resetOverrides,
          );
          final isWide = constraints.maxWidth >= 720;

          return ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 920, maxHeight: 620),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                header,
                const Divider(height: 1),
                Expanded(
                  child: isWide
                      ? Row(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            SizedBox(
                              width: 340,
                              child: SingleChildScrollView(child: form),
                            ),
                            const VerticalDivider(width: 1),
                            Expanded(child: preview),
                          ],
                        )
                      : Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            form,
                            const Divider(height: 1),
                            Expanded(child: preview),
                          ],
                        ),
                ),
                const Divider(height: 1),
                footer,
              ],
            ),
          );
        },
      ),
    );
  }
}
