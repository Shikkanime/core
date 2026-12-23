import 'package:material_ui/material_ui.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/core/widgets/pagination_bar.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/anime/anime_summary_model.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/viewmodels/anime_list_view_model.dart';
import 'package:shikkanime_admin/views/anime_list/widgets/anime_list_body.dart';

/// Catalog screen: the stored animes, one page at a time, searchable by title.
class AnimeListView extends StatefulWidget {
  /// Creates the anime catalog screen with an optional widget [key].
  const AnimeListView({super.key});

  @override
  State<AnimeListView> createState() => _AnimeListViewState();
}

class _AnimeListViewState extends State<AnimeListView> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback(
      (_) => context.read<AnimeListViewModel>().load(),
    );
  }

  late final _searchController = TextEditingController(
    text: context.read<AnimeListViewModel>().query,
  );

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  /// Pushes the detail screen for [anime] on top of the catalog list.
  void _open(AnimeSummaryModel anime) {
    // `push` keeps this list — page and search included — under the detail screen
    context.push(Routes.anime(anime.id), extra: anime);
  }

  @override
  Widget build(BuildContext context) {
    final localizations = AppLocalizations.of(context)!;
    final viewModel = context.watch<AnimeListViewModel>();

    return Scaffold(
      appBar: AppBar(
        title: Text(localizations.appTitle),
        actions: [
          IconButton(
            onPressed: viewModel.isLoading ? null : viewModel.load,
            tooltip: localizations.refresh,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
            child: TextField(
              controller: _searchController,
              onChanged: viewModel.search,
              decoration: InputDecoration(
                prefixIcon: const Icon(Icons.search),
                hintText: localizations.searchAnime,
                border: const OutlineInputBorder(),
                isDense: true,
              ),
            ),
          ),
          Expanded(
            child: AnimeListBody(viewModel: viewModel, onOpen: _open),
          ),
          PaginationBar(
            page: viewModel.page,
            totalPages: viewModel.totalPages,
            itemLabel: localizations.animeCount(viewModel.total),
            onFirst: () => viewModel.goToPage(1),
            onPrevious: () => viewModel.goToPage(viewModel.page - 1),
            onNext: () => viewModel.goToPage(viewModel.page + 1),
            onLast: () => viewModel.goToPage(viewModel.totalPages),
            onGoToPage: viewModel.goToPage,
          ),
        ],
      ),
    );
  }
}
