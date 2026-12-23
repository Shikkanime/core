import 'package:material_ui/material_ui.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/viewmodels/auth_view_model.dart';

/// Frame of the administration: a sidebar on the left, the current screen on the right.
///
/// The sidebar is the same navigation as the former server-rendered administration: the catalog,
/// the recent releases and the settings are one click away, and the selected entry follows the
/// URL so a reload or a shared link highlights the right one.
class AdminShell extends StatelessWidget {
  /// Creates the navigation shell wrapping [child] for the current route [location], with an optional widget [key].
  const AdminShell({super.key, required this.location, required this.child});

  /// Active route location used to highlight the selected navigation destination.
  final String location;

  /// Screen widget displayed beside the navigation rail.
  final Widget child;

  /// The navigation rail destination index matching [location].
  int get _selectedIndex {
    if (location.startsWith(Routes.episodes)) return 1;
    if (location.startsWith(Routes.trackedShows)) return 2;
    if (location.startsWith(Routes.settings)) return 3;

    return 0;
  }

  /// Navigates within [context] to the route corresponding to destination [index].
  void _navigate(BuildContext context, int index) {
    context.go(switch (index) {
      1 => Routes.episodes,
      2 => Routes.trackedShows,
      3 => Routes.settings,
      _ => Routes.animes,
    });
  }

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final username = context.watch<AuthViewModel>().user?.username;

    return Scaffold(
      body: Row(
        children: [
          NavigationRail(
            extended: true,
            selectedIndex: _selectedIndex,
            onDestinationSelected: (index) => _navigate(context, index),
            minExtendedWidth: 220,
            leading: Padding(
              padding: const EdgeInsets.fromLTRB(16, 20, 16, 28),
              child: Row(
                children: [
                  Icon(
                    Icons.play_circle_outline,
                    color: theme.colorScheme.primary,
                  ),
                  const SizedBox(width: 12),
                  // No flex child here: NavigationRail gives `leading` unbounded width
                  // constraints, where Expanded/Flexible cannot lay out.
                  Text(
                    localizations.appShortTitle,
                    style: theme.textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.bold,
                    ),
                    overflow: TextOverflow.ellipsis,
                  ),
                ],
              ),
            ),
            trailing: Expanded(
              child: Align(
                alignment: Alignment.bottomLeft,
                child: SizedBox(
                  width: 204,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(16, 12, 12, 16),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        if (username != null && username.isNotEmpty) ...[
                          Text(
                            localizations.signedInAs(username),
                            style: theme.textTheme.bodySmall,
                            overflow: TextOverflow.ellipsis,
                            maxLines: 1,
                          ),
                          const SizedBox(height: 8),
                        ],
                        TextButton.icon(
                          onPressed: () =>
                              context.read<AuthViewModel>().logout(),
                          icon: const Icon(Icons.logout, size: 18),
                          label: Text(localizations.signOut),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            destinations: [
              NavigationRailDestination(
                icon: const Icon(Icons.movie_outlined),
                selectedIcon: const Icon(Icons.movie),
                label: Text(localizations.navigationAnimes),
              ),
              NavigationRailDestination(
                icon: const Icon(Icons.new_releases_outlined),
                selectedIcon: const Icon(Icons.new_releases),
                label: Text(localizations.navigationEpisodes),
              ),
              NavigationRailDestination(
                icon: const Icon(Icons.live_tv_outlined),
                selectedIcon: const Icon(Icons.live_tv),
                label: Text(localizations.navigationTrackedShows),
              ),
              NavigationRailDestination(
                icon: const Icon(Icons.settings_outlined),
                selectedIcon: const Icon(Icons.settings),
                label: Text(localizations.settings),
              ),
            ],
          ),
          const VerticalDivider(width: 1),
          Expanded(child: child),
        ],
      ),
    );
  }
}
