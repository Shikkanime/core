import 'dart:async';

import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';
import 'package:shikkanime_admin/models/paged_result.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';
import 'package:shikkanime_admin/repositories/tracked_show_repository.dart';
import 'package:shikkanime_admin/viewmodels/paged_view_model.dart';

/// State of the tracked shows screen: paging, search and row mutations.
class TrackedShowListViewModel extends PagedViewModel<TrackedShowModel> {
  static const _searchDebounce = Duration(milliseconds: 300);

  /// Creates a [TrackedShowListViewModel] backed by [_repository] with optional
  /// initial [search] and [page].
  TrackedShowListViewModel(this._repository, {String? search, int page = 1})
    : _query = search?.trim() ?? '',
      super(initialPage: page);

  final TrackedShowRepository _repository;
  final Set<String> _busyIds = {};

  Timer? _debounce;
  String _query;

  /// Rows currently displayed on the active page.
  List<TrackedShowModel> get shows => items;

  /// Search term sent to the API, empty when unfiltered.
  String get query => _query;

  /// Whether a mutation request is currently running for [id].
  bool isBusy(String id) => _busyIds.contains(id);

  /// Updates the search term to [value] and reloads page 1 after a short debounce.
  void search(String value) {
    _query = value.trim();
    _debounce?.cancel();
    _debounce = Timer(_searchDebounce, () => load(page: 1));
    notifyListeners();
  }

  /// Registers a tracked show for [platform] and [platformId] with optional
  /// [label] and [enabled] flag, reloading the first page on success.
  Future<ApiResult<TrackedShowModel>> createShow({
    required Platform platform,
    required String platformId,
    String? label,
    bool enabled = true,
  }) async {
    final result = await _repository.create(
      platform: platform,
      platformId: platformId,
      label: label,
      enabled: enabled,
    );

    if (result is ApiSuccess<TrackedShowModel>) {
      await load(page: 1);
    }

    return result;
  }

  /// Toggles the enabled state of [show] and refreshes its row in place.
  Future<ApiResult<TrackedShowModel>> toggleEnabled(
    TrackedShowModel show,
  ) async {
    return _updateShow(show.id, label: show.label, enabled: !show.enabled);
  }

  /// Updates the optional [label] of [show] while keeping its enabled state.
  Future<ApiResult<TrackedShowModel>> updateLabel(
    TrackedShowModel show,
    String? label,
  ) async {
    return _updateShow(show.id, label: label, enabled: show.enabled);
  }

  /// Deletes [show] and reloads the current page on success.
  Future<ApiResult<void>> deleteShow(TrackedShowModel show) async {
    _busyIds.add(show.id);
    notifyListeners();

    final result = await _repository.delete(show.id);

    _busyIds.remove(show.id);
    if (result is ApiSuccess<void>) {
      final targetPage = items.length == 1 && page > 1 ? page - 1 : page;
      await load(page: targetPage);
    } else {
      notifyListeners();
    }

    return result;
  }

  /// Updates [label] and [enabled] state for tracked show [id] and replaces
  /// its row in place on success.
  Future<ApiResult<TrackedShowModel>> _updateShow(
    String id, {
    String? label,
    required bool enabled,
  }) async {
    _busyIds.add(id);
    notifyListeners();

    final result = await _repository.update(id, label: label, enabled: enabled);

    _busyIds.remove(id);
    if (result case ApiSuccess<TrackedShowModel>(:final data)) {
      final index = items.indexWhere((element) => element.id == id);
      if (index != -1) {
        items[index] = data;
      }
    }
    notifyListeners();

    return result;
  }

  @override
  Future<ApiResult<PagedResult<TrackedShowModel>>> fetchPage(int page) {
    return _repository.findPage(
      page: page,
      size: pageSize,
      platform: Platform.PRIME_VIDEO,
      search: _query.isEmpty ? null : _query,
    );
  }

  @override
  void dispose() {
    _debounce?.cancel();
    super.dispose();
  }
}
