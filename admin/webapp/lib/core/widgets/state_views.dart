import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';

/// Retryable failure of a screen that could not read the API.
class ErrorStateView extends StatelessWidget {
  /// Creates a retryable error view with [message], [onRetry], and an optional widget [key].
  const ErrorStateView({
    super.key,
    required this.message,
    required this.onRetry,
  });

  /// Optional error detail displayed below the heading.
  final String? message;

  /// Callback invoked when the administrator presses the retry button.
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;

    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(
              Icons.cloud_off,
              size: 48,
              color: Theme.of(context).colorScheme.error,
            ),
            const SizedBox(height: 16),
            Text(
              localizations.loadError,
              style: Theme.of(context).textTheme.titleMedium,
              textAlign: TextAlign.center,
            ),
            if (message != null) ...[
              const SizedBox(height: 8),
              Text(
                message!,
                style: Theme.of(context).textTheme.bodySmall,
                textAlign: TextAlign.center,
              ),
            ],
            const SizedBox(height: 16),
            FilledButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh),
              label: Text(localizations.retry),
            ),
          ],
        ),
      ),
    );
  }
}

/// Placeholder of an empty collection.
class EmptyStateView extends StatelessWidget {
  /// Creates an empty-collection placeholder showing [message] with an optional widget [key].
  const EmptyStateView({super.key, required this.message});

  /// Descriptive text centered in the view.
  final String message;

  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(24),
      child: Text(
        message,
        style: Theme.of(context).textTheme.bodyLarge,
        textAlign: TextAlign.center,
      ),
    ),
  );
}
