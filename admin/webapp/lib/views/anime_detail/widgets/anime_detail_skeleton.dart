import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/widgets/app_skeleton.dart';

/// Placeholder of the anime card while the detail loads.
class AnimeDetailSkeleton extends StatelessWidget {
  /// Creates an anime detail placeholder with an optional widget [key].
  const AnimeDetailSkeleton({super.key});

  @override
  Widget build(BuildContext context) => const Card(
    child: Padding(
      padding: EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          AppSkeleton(height: 20, width: 240),
          SizedBox(height: 16),
          AppSkeleton(height: 12),
          SizedBox(height: 8),
          AppSkeleton(height: 12),
          SizedBox(height: 8),
          AppSkeleton(height: 12, width: 320),
          SizedBox(height: 16),
          AppSkeleton(height: 12, width: 200),
        ],
      ),
    ),
  );
}
