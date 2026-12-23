import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/widgets/app_skeleton.dart';

/// Placeholder rows shown while the tracked shows list loads.
class TrackedShowsSkeleton extends StatelessWidget {
  /// Creates a tracked shows placeholder with [rows] items and an optional widget [key].
  const TrackedShowsSkeleton({super.key, this.rows = 8});

  /// Number of placeholder rows displayed.
  final int rows;

  @override
  Widget build(BuildContext context) => ListView.separated(
    itemCount: rows,
    separatorBuilder: (context, index) => const Divider(height: 1),
    itemBuilder: (context, index) => const Padding(
      padding: EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: AppSkeleton(height: 44),
    ),
  );
}
