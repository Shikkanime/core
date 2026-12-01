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
  static const animes = '/animes';
  static const episodes = '/episodes';
  static const settings = '/settings';

  static String anime(String id) => '$animes/$id';

  static String episode(String episodeId) => '$episodes/$episodeId';
}

/// Builds the router of the administration.
///
/// The list screens read their filters from the query string, so a page or a search is part of the
/// address and survives a reload. The detail screens take the identifier from the path and use the
/// pushed row only as the title placeholder shown before the data arrives.
GoRouter createRouter() => GoRouter(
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
          builder: (context, state) => ChangeNotifierProvider(
            create: (context) => AnimeListViewModel(
              context.read<AnimeRepository>(),
              search: state.uri.queryParameters['search'],
              page: int.tryParse(state.uri.queryParameters['page'] ?? '') ?? 1,
            ),
            child: const AnimeListView(),
          ),
        ),
        GoRoute(
          path: '${Routes.animes}/:id',
          builder: (context, state) {
            // `extra` is shared by every route of the match: a deeper route may carry
            // another payload, so only an AnimeSummaryModel is used as the title.
            final extra = state.extra;

            return ChangeNotifierProvider(
              create: (context) => AnimeDetailViewModel(
                context.read<AnimeRepository>(),
                context.read<EpisodeRepository>(),
                state.pathParameters['id']!,
                extra is AnimeSummaryModel ? extra.normalizedTitle : '',
              ),
              child: const AnimeDetailView(),
            );
          },
        ),
        GoRoute(
          path: Routes.episodes,
          builder: (context, state) => ChangeNotifierProvider(
            create: (context) =>
                LatestEpisodesViewModel(context.read<EpisodeRepository>()),
            child: const LatestEpisodesView(),
          ),
        ),
        GoRoute(
          path: '${Routes.episodes}/:episodeId',
          builder: (context, state) {
            final extra = state.extra;

            return ChangeNotifierProvider(
              create: (context) => EpisodeDetailViewModel(
                context.read<EpisodeRepository>(),
                state.pathParameters['episodeId']!,
              ),
              child: EpisodeDetailView(
                episodeId: state.pathParameters['episodeId']!,
                initialTitle: extra is String ? extra : null,
              ),
            );
          },
        ),
        GoRoute(
          path: Routes.settings,
          builder: (context, state) => const SettingsView(),
        ),
      ],
    ),
  ],
);
