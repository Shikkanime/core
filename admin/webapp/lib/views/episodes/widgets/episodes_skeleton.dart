import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/widgets/app_skeleton.dart';

/// Placeholder of the release rows while the first page loads.
class EpisodesSkeleton extends StatelessWidget {
  /// Creates an episodes placeholder with [rows] items and an optional widget [key].
  const EpisodesSkeleton({super.key, this.rows = 10});

  /// Number of placeholder rows displayed.
  final int rows;

  @override
  Widget build(BuildContext context) => ListView.separated(
    itemCount: rows,
    separatorBuilder: (context, index) => const Divider(height: 1),
    itemBuilder: (context, index) => const Padding(
      padding: EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: AppSkeleton(height: 40),
    ),
  );
}
