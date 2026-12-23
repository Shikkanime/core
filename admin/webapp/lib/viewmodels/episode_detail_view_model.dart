import 'package:flutter/foundation.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/models/episode/episode_detail_model.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';

/// State of the episode detail screen: the stored episode and its loading state.
class EpisodeDetailViewModel extends ChangeNotifier {
  /// Creates an [EpisodeDetailViewModel] backed by [_repository] for [episodeId].
  EpisodeDetailViewModel(this._repository, this.episodeId);

  final EpisodeRepository _repository;

  /// Identifier of the episode being displayed.
  final String episodeId;

  EpisodeDetailModel? _episode;
  bool _loading = false;
  bool _savingReleaseDate = false;
  String? _error;

  /// Loaded episode details, or `null` before loading completes.
  EpisodeDetailModel? get episode => _episode;

  /// Whether the episode fetch request is in flight.
  bool get isLoading => _loading;

  /// Whether a broadcast date override or release is in flight.
  bool get isSavingReleaseDate => _savingReleaseDate;

  /// Error message from the last failed load, or `null`.
  String? get error => _error;

  /// Loads the episode displayed by the screen.
  Future<void> load() async {
    _loading = true;
    _error = null;
    notifyListeners();

    final result = await _repository.findById(episodeId);

    switch (result) {
      case ApiSuccess<EpisodeDetailModel>(:final data):
        _episode = data;
      case ApiFailure<EpisodeDetailModel>(:final error):
        _error = error;
    }

    _loading = false;
    notifyListeners();
  }

  /// Overrides the broadcast date of the episode to [releaseDateTime].
  ///
  /// The date is marked as manually managed, so platform harvests keep it. Returns `null` on
  /// success, or the error message to display.
  Future<String?> updateReleaseDate(DateTime releaseDateTime) =>
      _mutateReleaseDate(
        () => _repository.updateReleaseDate(episodeId, releaseDateTime),
      );

  /// Releases the manual management of the broadcast date of the episode.
  ///
  /// The current date is kept until a platform harvest replaces it. Returns `null` on success,
  /// or the error message to display.
  Future<String?> resetReleaseDate() =>
      _mutateReleaseDate(() => _repository.resetReleaseDate(episodeId));

  /// Runs a broadcast date mutation [call] and updates the stored episode on success.
  Future<String?> _mutateReleaseDate(
    Future<ApiResult<EpisodeDetailModel>> Function() call,
  ) async {
    _savingReleaseDate = true;
    notifyListeners();

    final result = await call();

    _savingReleaseDate = false;

    switch (result) {
      case ApiSuccess<EpisodeDetailModel>(:final data):
        _episode = data;
        notifyListeners();
        return null;
      case ApiFailure<EpisodeDetailModel>(:final error):
        notifyListeners();
        return error;
    }
  }
}
