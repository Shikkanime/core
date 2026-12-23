import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/models/anime/anime_summary_model.dart';
import 'package:shikkanime_admin/repositories/anime_repository.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/viewmodels/anime_detail_view_model.dart';
import 'package:shikkanime_admin/viewmodels/anime_list_view_model.dart';
import 'package:shikkanime_admin/viewmodels/episode_detail_view_model.dart';
import 'package:shikkanime_admin/viewmodels/latest_episodes_view_model.dart';
import 'package:shikkanime_admin/views/anime_detail/anime_detail_view.dart';
import 'package:shikkanime_admin/views/anime_list/anime_list_view.dart';
import 'package:shikkanime_admin/views/episode_detail/episode_detail_view.dart';
import 'package:shikkanime_admin/views/episodes/episodes_view.dart';
import 'package:shikkanime_admin/views/settings/settings_view.dart';
import 'package:shikkanime_admin/views/shell/admin_shell.dart';

/// Address of the administration screens.
///
/// Every screen owns a flat URL, so the browser history, a reload and a shared link all reach
/// the same view, and `push` keeps the previous page — with its state — underneath a detail
/// screen: an anime is `/animes/<id>` and an episode `/episodes/<id>`, whichever list opened it.
abstract final class Routes {
  /// Path of the anime catalog list screen.
  static const animes = '/animes';

  /// Path of the latest episodes list screen.
  static const episodes = '/episodes';

  /// Path of the application settings screen.
  static const settings = '/settings';

  /// Returns the detail route path for the anime identified by [id].
  static String anime(String id) => '$animes/$id';


  /// Returns the detail route path for the episode identified by [episodeId].
  static String episode(String episodeId) => '$episodes/$episodeId';
}

/// Transition of the detail screens that fades and scales [child] in using [animation].
///
/// Leaves [context] and [secondaryAnimation] unused so the page opens like a dialog over the list
/// instead of sliding in like a pushed route.
Widget _detailTransition(
  BuildContext context,
  Animation<double> animation,
  Animation<double> secondaryAnimation,
  Widget child,
) {
  final curved = CurvedAnimation(parent: animation, curve: Curves.easeOutCubic);

  return FadeTransition(
    opacity: curved,
    child: ScaleTransition(
      scale: Tween<double>(begin: 0.97, end: 1).animate(curved),
      child: child,
    ),
  );
}

/// Builds the router of the administration.
///
/// The list screens read their filters from the query string, so a page or a search is part of the
/// address and survives a reload. The detail screens take the identifier from the path and use the
/// pushed row only as the title placeholder shown before the data arrives.
///
/// The tab screens switch without animation — the navigation rail already shows the change —
/// while the detail screens open with a dialog-like transition since they are pushed on top of
/// a list.
GoRouter createRouter() {
  // Pushed detail screens must appear in the address bar: without this flag the router
  // reports the base route (`/animes`) to the platform after a `push`, so the URL never
  // changes, a reload loses the detail and a shared link cannot reach it.
  GoRouter.optionURLReflectsImperativeAPIs = true;

  return GoRouter(
    initialLocation: Routes.animes,
    routes: [
      ShellRoute(
        builder: (context, state, child) =>
            AdminShell(location: state.uri.path, child: child),
        routes: [
          // The detail screens are siblings of their lists, not children: a flat match produces
          // a single page, so `push` stacks exactly one page and the back button always returns
          // to the screen the user came from, state included.
          GoRoute(
            path: Routes.animes,
            pageBuilder: (context, state) => NoTransitionPage(
              key: state.pageKey,
              child: ChangeNotifierProvider(
                create: (context) => AnimeListViewModel(
                  context.read<AnimeRepository>(),
                  search: state.uri.queryParameters['search'],
                  page:
                      int.tryParse(state.uri.queryParameters['page'] ?? '') ??
                      1,
                ),
                child: const AnimeListView(),
              ),
            ),
          ),
          GoRoute(
            path: '${Routes.animes}/:id',
            pageBuilder: (context, state) {
              // `extra` is shared by every route of the match: a deeper route may carry
              // another payload, so only an AnimeSummaryModel is used as the title.
              final extra = state.extra;

              return CustomTransitionPage(
                key: state.pageKey,
                transitionsBuilder: _detailTransition,
                child: ChangeNotifierProvider(
                  create: (context) => AnimeDetailViewModel(
                    context.read<AnimeRepository>(),
                    context.read<EpisodeRepository>(),
                    state.pathParameters['id']!,
                    extra is AnimeSummaryModel ? extra.normalizedTitle : '',
                  ),
                  child: const AnimeDetailView(),
                ),
              );
            },
          ),
          GoRoute(
            path: Routes.episodes,
            pageBuilder: (context, state) => NoTransitionPage(
              key: state.pageKey,
              child: ChangeNotifierProvider(
                create: (context) =>
                    LatestEpisodesViewModel(context.read<EpisodeRepository>()),
                child: const LatestEpisodesView(),
              ),
            ),
          ),
          GoRoute(
            path: '${Routes.episodes}/:episodeId',
            pageBuilder: (context, state) {
              final extra = state.extra;

              return CustomTransitionPage(
                key: state.pageKey,
                transitionsBuilder: _detailTransition,
                child: ChangeNotifierProvider(
                  create: (context) => EpisodeDetailViewModel(
                    context.read<EpisodeRepository>(),
                    state.pathParameters['episodeId']!,
                  ),
                  child: EpisodeDetailView(
                    episodeId: state.pathParameters['episodeId']!,
                    initialTitle: extra is String ? extra : null,
                  ),
                ),
              );
            },
          ),
          GoRoute(
            path: Routes.settings,
            pageBuilder: (context, state) => NoTransitionPage(
              key: state.pageKey,
              child: const SettingsView(),
            ),
          ),
        ],
      ),
    ],
  );
}
