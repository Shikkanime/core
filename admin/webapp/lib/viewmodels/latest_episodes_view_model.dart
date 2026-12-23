import 'package:shikkanime_admin/core/episodes/release_date_scheduler.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/models/episode/bulk_release_dates_result_model.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';
import 'package:shikkanime_admin/models/paged_result.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/viewmodels/paged_view_model.dart';

/// State of the episode list: the page displayed, newest release first, and cross-page selection.
///
/// Tracks selected episodes by identifier so administrators can pick episodes across multiple
/// pages before opening the bulk release date editor.
class LatestEpisodesViewModel extends PagedViewModel<LatestEpisodeModel> {
  /// Creates a view model backed by [_repository].
  LatestEpisodesViewModel(this._repository);

  final EpisodeRepository _repository;
  final Map<String, LatestEpisodeModel> _selectedEpisodes = {};
  bool _isUpdatingReleaseDates = false;

  /// Rows of the release list page currently displayed.
  List<LatestEpisodeModel> get episodes => items;

  /// Number of episodes currently selected across all visited pages.
  int get selectedCount => _selectedEpisodes.length;

  /// Whether at least one episode is currently selected for bulk editing.
  bool get hasSelection => _selectedEpisodes.isNotEmpty;

  /// Selected episodes sorted deterministically for smart release date scheduling.
  List<LatestEpisodeModel> get selectedEpisodes =>
      sortEpisodesForScheduling(_selectedEpisodes.values);

  /// Whether a bulk broadcast date update is currently in flight.
  bool get isUpdatingReleaseDates => _isUpdatingReleaseDates;

  /// Whether the episode with identifier [id] is part of the current selection.
  bool isSelected(String id) => _selectedEpisodes.containsKey(id);

  /// Whether every episode on the currently displayed page is selected.
  bool get isCurrentPageAllSelected =>
      items.isNotEmpty &&
      items.every((episode) => _selectedEpisodes.containsKey(episode.id));

  /// Whether some, but not all, episodes on the currently displayed page are selected.
  bool get isCurrentPagePartiallySelected {
    if (items.isEmpty) return false;
    final selectedOnPage = items
        .where((episode) => _selectedEpisodes.containsKey(episode.id))
        .length;
    return selectedOnPage > 0 && selectedOnPage < items.length;
  }

  /// Adds [episode] to the selection when absent, or removes it when already selected.
  void toggleSelection(LatestEpisodeModel episode) {
    if (_selectedEpisodes.containsKey(episode.id)) {
      _selectedEpisodes.remove(episode.id);
    } else {
      _selectedEpisodes[episode.id] = episode;
    }
    notifyListeners();
  }

  /// Selects every episode on the current page, or deselects them all if already fully selected.
  ///
  /// Episodes selected on other pages are preserved when toggling the current page off.
  void toggleSelectCurrentPage() {
    if (items.isEmpty) return;

    if (isCurrentPageAllSelected) {
      for (final episode in items) {
        _selectedEpisodes.remove(episode.id);
      }
    } else {
      for (final episode in items) {
        _selectedEpisodes[episode.id] = episode;
      }
    }
    notifyListeners();
  }

  /// Clears every selected episode across all pages.
  void clearSelection() {
    if (_selectedEpisodes.isEmpty) return;
    _selectedEpisodes.clear();
    notifyListeners();
  }

  /// Applies manual broadcast date [updates] to the selected episodes in a
  /// single transaction.
  ///
  /// Clears the selection and reloads the current page on success so the displayed dates reflect
  /// the server state. Returns `null` on success, or an error message to display on failure while
  /// preserving the selection so the administrator can retry.
  Future<String?> updateSelectedReleaseDates(
    Map<String, DateTime> updates,
  ) async {
    _isUpdatingReleaseDates = true;
    notifyListeners();

    final result = await _repository.updateReleaseDates(updates);

    switch (result) {
      case ApiSuccess<BulkReleaseDatesResultModel>():
        _selectedEpisodes.clear();
        await load(page: page);
        _isUpdatingReleaseDates = false;
        notifyListeners();
        return null;
      case ApiFailure<BulkReleaseDatesResultModel>(:final error):
        _isUpdatingReleaseDates = false;
        notifyListeners();
        return error ?? 'Unable to update release dates';
    }
  }

  @override
  Future<void> load({int? page}) async {
    await super.load(page: page);

    var refreshed = false;
    for (final episode in items) {
      if (_selectedEpisodes.containsKey(episode.id)) {
        _selectedEpisodes[episode.id] = episode;
        refreshed = true;
      }
    }
    if (refreshed) {
      notifyListeners();
    }
  }

  @override
  Future<ApiResult<PagedResult<LatestEpisodeModel>>> fetchPage(int page) {
    return _repository.findLatest(page: page, size: pageSize);
  }
}
