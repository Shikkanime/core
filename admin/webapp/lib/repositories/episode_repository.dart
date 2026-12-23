import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/network/response_decoder.dart';
import 'package:shikkanime_admin/models/episode/bulk_release_dates_result_model.dart';
import 'package:shikkanime_admin/models/episode/episode_detail_model.dart';
import 'package:shikkanime_admin/models/episode/episode_summary_model.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';
import 'package:shikkanime_admin/models/paged_result.dart';

/// Reads and updates the stored episodes of an anime.
class EpisodeRepository {
  static const _summaryDecoder = ResponseDecoder<EpisodeSummaryModel>(
    fromJson: EpisodeSummaryModel.fromJson,
    fromProtobuf: EpisodeSummaryModel.fromProtobuf,
    fromCbor: EpisodeSummaryModel.fromCbor,
  );
  static const _latestDecoder = ResponseDecoder<LatestEpisodeModel>(
    fromJson: LatestEpisodeModel.fromJson,
    fromProtobuf: LatestEpisodeModel.fromProtobuf,
    fromCbor: LatestEpisodeModel.fromCbor,
  );
  static const _detailDecoder = ResponseDecoder<EpisodeDetailModel>(
    fromJson: EpisodeDetailModel.fromJson,
    fromProtobuf: EpisodeDetailModel.fromProtobuf,
    fromCbor: EpisodeDetailModel.fromCbor,
  );
  static const _bulkResultDecoder =
      ResponseDecoder<BulkReleaseDatesResultModel>(
        fromJson: BulkReleaseDatesResultModel.fromJson,
        fromProtobuf: BulkReleaseDatesResultModel.fromProtobuf,
        fromCbor: BulkReleaseDatesResultModel.fromCbor,
      );

  /// Creates an [EpisodeRepository] backed by [_httpClient].
  const EpisodeRepository(this._httpClient);

  final HttpClient _httpClient;

  /// Loads one [page] of [size] episodes belonging to [animeId].
  Future<ApiResult<PagedResult<EpisodeSummaryModel>>> findPageByAnimeId(
    String animeId, {
    int page = 1,
    int size = 20,
  }) => _httpClient.get<PagedResult<EpisodeSummaryModel>>(
    'v1/episodes',
    decoder: ResponseDecoder.paged(_summaryDecoder),
    queryParameters: {'animeId': animeId, 'page': page, 'size': size},
  );

  /// Loads one [page] of [size] episodes ordered by newest broadcast date.
  Future<ApiResult<PagedResult<LatestEpisodeModel>>> findLatest({
    int page = 1,
    int size = 20,
  }) => _httpClient.get<PagedResult<LatestEpisodeModel>>(
    'v1/episodes/latest',
    decoder: ResponseDecoder.paged(_latestDecoder),
    queryParameters: {'page': page, 'size': size},
  );

  /// Loads the full detail of the episode identified by [id].
  Future<ApiResult<EpisodeDetailModel>> findById(String id) =>
      _httpClient.get<EpisodeDetailModel>(
        'v1/episodes/$id',
        decoder: _detailDecoder,
      );

  /// Pins the broadcast date of episode [id] to [releaseDateTime].
  Future<ApiResult<EpisodeDetailModel>> updateReleaseDate(
    String id,
    DateTime releaseDateTime,
  ) => _httpClient.patch<EpisodeDetailModel>(
    'v1/episodes/$id/release-date',
    body: {'releaseDateTime': releaseDateTime.toIso8601String()},
    decoder: _detailDecoder,
  );

  /// Releases the manual broadcast date override of episode [id].
  Future<ApiResult<EpisodeDetailModel>> resetReleaseDate(String id) =>
      _httpClient.post<EpisodeDetailModel>(
        'v1/episodes/$id/release-date/reset',
        decoder: _detailDecoder,
      );

  /// Overrides the broadcast dates of all episodes in [updates] atomically.
  Future<ApiResult<BulkReleaseDatesResultModel>> updateReleaseDates(
    Map<String, DateTime> updates,
  ) => _httpClient.patch<BulkReleaseDatesResultModel>(
    'v1/episodes/release-dates',
    body: {
      'updates': updates.entries
          .map(
            (entry) => {
              'episodeId': entry.key,
              'releaseDateTime': entry.value.toIso8601String(),
            },
          )
          .toList(),
    },
    decoder: _bulkResultDecoder,
  );
}
