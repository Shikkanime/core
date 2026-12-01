import 'package:flutter/foundation.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/models/episode/episode_detail_model.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';

/// State of the episode detail screen: the stored episode and its loading state.
class EpisodeDetailViewModel extends ChangeNotifier {
  EpisodeDetailViewModel(this._repository, this.episodeId);

  final EpisodeRepository _repository;
  final String episodeId;

  EpisodeDetailModel? _episode;
  bool _loading = false;
  bool _savingReleaseDate = false;
  String? _error;

  EpisodeDetailModel? get episode => _episode;

  bool get isLoading => _loading;

  /// Whether a broadcast date override or release is in flight.
  bool get isSavingReleaseDate => _savingReleaseDate;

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

  /// Overrides the broadcast date of the episode.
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
