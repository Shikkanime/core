import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/network/response_decoder.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';
import 'package:shikkanime_admin/models/paged_result.dart';
import 'package:shikkanime_admin/models/tracked_show/tracked_show_model.dart';

/// Reads and manages streaming platform shows tracked for periodic harvesting.
class TrackedShowRepository {
  static const _showDecoder = ResponseDecoder<TrackedShowModel>(
    fromJson: TrackedShowModel.fromJson,
    fromProtobuf: TrackedShowModel.fromProtobuf,
    fromCbor: TrackedShowModel.fromCbor,
  );

  /// Creates a [TrackedShowRepository] backed by [_httpClient].
  const TrackedShowRepository(this._httpClient);

  final HttpClient _httpClient;

  /// Loads one [page] of [size] tracked shows filtered by [platform] and [search].
  Future<ApiResult<PagedResult<TrackedShowModel>>> findPage({
    int page = 1,
    int size = 20,
    Platform? platform,
    String? search,
  }) => _httpClient.get<PagedResult<TrackedShowModel>>(
    'v1/tracked-shows',
    decoder: ResponseDecoder.paged(_showDecoder),
    queryParameters: {
      'page': page,
      'size': size,
      if (platform != null) 'platform': platform.name,
      if (search != null && search.isNotEmpty) 'search': search,
    },
  );

  /// Registers a tracked show for [platform] using [platformId], [label], and [enabled].
  Future<ApiResult<TrackedShowModel>> create({
    required Platform platform,
    required String platformId,
    String? label,
    bool enabled = true,
  }) => _httpClient.post<TrackedShowModel>(
    'v1/tracked-shows',
    body: {
      'platform': platform.name,
      'platformId': platformId,
      'label': label,
      'enabled': enabled,
    },
    decoder: _showDecoder,
  );

  /// Updates the [label] and [enabled] state of the tracked show [id].
  Future<ApiResult<TrackedShowModel>> update(
    String id, {
    String? label,
    required bool enabled,
  }) => _httpClient.patch<TrackedShowModel>(
    'v1/tracked-shows/$id',
    body: {'label': label, 'enabled': enabled},
    decoder: _showDecoder,
  );

  /// Removes the tracked show [id] without deleting harvested catalog rows.
  Future<ApiResult<void>> delete(String id) =>
      _httpClient.post<void>('v1/tracked-shows/$id/delete');
}
