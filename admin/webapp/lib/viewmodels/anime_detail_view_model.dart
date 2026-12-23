import 'package:flutter/foundation.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/models/anime/anime_detail_model.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/models/paged_result.dart';
import 'package:shikkanime_admin/models/episode/episode_summary_model.dart';
import 'package:shikkanime_admin/repositories/anime_repository.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';

/// State of the anime detail screen: the anime and the page of its episodes.
class AnimeDetailViewModel extends ChangeNotifier {
  /// Number of episodes requested per page.
  static const pageSize = 20;

  /// Creates an [AnimeDetailViewModel] backed by [_animeRepository] and
  /// [_episodeRepository] for [animeId] with [initialTitle].
  AnimeDetailViewModel(
    this._animeRepository,
    this._episodeRepository,
    this.animeId,
    this.initialTitle,
  );

  final AnimeRepository _animeRepository;
  final EpisodeRepository _episodeRepository;

  /// Identifier of the anime being displayed.
  final String animeId;

  /// Fallback title shown before the full anime finishes loading.
  final String initialTitle;

  final _episodes = <EpisodeSummaryModel>[];

  AnimeDetailModel? _anime;
  int _animeRequestId = 0;
  int _episodeRequestId = 0;
  bool _animeLoading = false;
  bool _episodesLoading = false;
  bool _savingImage = false;
  String? _animeError;
  String? _episodesError;
  int _page = 1;
  int _totalPages = 0;
  int _totalElements = 0;

  /// Loaded anime details, or `null` before loading completes.
  AnimeDetailModel? get anime => _anime;

  /// Normalized anime title once loaded, or [initialTitle] beforehand.
  String get title => _anime?.normalizedTitle ?? initialTitle;

  /// Episodes on the currently displayed page.
  List<EpisodeSummaryModel> get episodes => _episodes;

  /// Whether the anime detail request is in flight.
  bool get isAnimeLoading => _animeLoading;

  /// Whether the episode page request is in flight.
  bool get isEpisodesLoading => _episodesLoading;

  /// Whether an artwork override or release is in flight.
  bool get isSavingImage => _savingImage;

  /// Error message from loading the anime details, or `null`.
  String? get animeError => _animeError;

  /// Error message from loading the episode page, or `null`.
  String? get episodesError => _episodesError;

  /// One-based index of the current episode page.
  int get page => _page;

  /// Total number of episode pages.
  int get totalPages => _totalPages;

  /// Total number of episodes across all pages.
  int get totalElements => _totalElements;

  /// Whether a previous episode page exists.
  bool get canPrevious => _page > 1;

  /// Whether a next episode page exists.
  bool get canNext => _page < _totalPages;

  /// Loads the full anime and the first page of its episodes.
  Future<void> load() async {
    await Future.wait([_loadAnime(), loadEpisodes(1)]);
  }

  /// Fetches the full anime aggregate and updates loading and error state.
  Future<void> _loadAnime() async {
    final requestId = ++_animeRequestId;

    _animeLoading = true;
    _animeError = null;
    notifyListeners();

    final result = await _animeRepository.findById(animeId);

    if (requestId != _animeRequestId) return;

    switch (result) {
      case ApiSuccess<AnimeDetailModel>(:final data):
        _anime = data;
      case ApiFailure<AnimeDetailModel>(:final error):
        _animeError = error;
    }

    _animeLoading = false;
    notifyListeners();
  }

  /// Loads episode [page] for the anime.
  Future<void> loadEpisodes(int page) async {
    final requestId = ++_episodeRequestId;

    _episodesLoading = true;
    _episodesError = null;
    notifyListeners();

    final result = await _episodeRepository.findPageByAnimeId(
      animeId,
      page: page,
      size: pageSize,
    );

    if (requestId != _episodeRequestId) return;

    switch (result) {
      case ApiSuccess<PagedResult<EpisodeSummaryModel>>(:final data):
        _episodes
          ..clear()
          ..addAll(data.data);
        _page = data.page;
        _totalPages = data.totalPages;
        _totalElements = data.totalElements;
      case ApiFailure<PagedResult<EpisodeSummaryModel>>(:final error):
        _episodesError = error;
    }

    _episodesLoading = false;
    notifyListeners();
  }

  /// Loads episode [page] selected in the episode paginator.
  void goToPage(int page) {
    final target = page.clamp(1, _totalPages == 0 ? 1 : _totalPages);

    if (target == _page && !_episodesLoading) return;

    loadEpisodes(target);
  }

  /// Overrides the artwork of [image] with [url] for the anime.
  ///
  /// The image is marked as manually managed, so platform harvests keep it. Returns `null` on
  /// success, or the error message to display.
  Future<String?> updateImage(ImageModel image, String url) => _mutateImage(
    () => _animeRepository.updateImage(animeId, image.type, url),
  );

  /// Releases the manual management of [image] for the anime.
  ///
  /// The current URL is kept until a platform harvest replaces it. Returns `null` on success,
  /// or the error message to display.
  Future<String?> resetImage(ImageModel image) =>
      _mutateImage(() => _animeRepository.resetImage(animeId, image.type));

  /// Runs an artwork mutation [call] and reloads the anime on success.
  Future<String?> _mutateImage(
    Future<ApiResult<ImageModel>> Function() call,
  ) async {
    _savingImage = true;
    notifyListeners();

    final result = await call();

    _savingImage = false;

    switch (result) {
      case ApiSuccess<ImageModel>():
        // Reload the aggregate so the artwork section reflects the stored row
        await _loadAnime();
        return null;
      case ApiFailure<ImageModel>(:final error):
        notifyListeners();
        return error;
    }
  }
}
