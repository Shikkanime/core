import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';

/// Confirmation dialog before removing a tracked show from the database list.
class DeleteTrackedShowDialog extends StatelessWidget {
  /// Creates a confirmation dialog for removing [show], with an optional widget [key].
  const DeleteTrackedShowDialog({super.key, required this.show});

  /// Tracked show proposed for removal.
  final TrackedShowModel show;

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final displayName = show.animeTitle ?? show.label ?? show.platformId;

    return AlertDialog(
      title: Text(localizations.deleteTrackedShowTitle),
      content: Text(localizations.deleteTrackedShowConfirm(displayName)),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(false),
          child: Text(localizations.cancel),
        ),
        FilledButton(
          onPressed: () => Navigator.of(context).pop(true),
          child: Text(localizations.deleteTrackedShow),
        ),
      ],
    );
  }
}
