import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/network/schemas.dart';
import 'package:shikkanime_admin/models/episode/bulk_release_dates_result_model.dart';
import 'package:shikkanime_admin/models/episode/episode_detail_model.dart';
import 'package:shikkanime_admin/models/episode/episode_summary_model.dart';
import 'package:shikkanime_admin/models/episode/latest_episode_model.dart';
import 'package:shikkanime_admin/models/paged_result.dart';

/// Reads the stored episodes of an anime.
class EpisodeRepository {
  const EpisodeRepository(this._httpClient);

  final HttpClient _httpClient;

  /// Loads one page of the episodes of an anime.
  Future<ApiResult<PagedResult<EpisodeSummaryModel>>> findPageByAnimeId(
    String animeId, {
    int page = 1,
    int size = 20,
  }) async {
    final response = await _httpClient.get<Map<String, dynamic>>(
      'v1/episodes',
      protoSchema: pageSchema(episodeSummaryModelProtoSchema),
      queryParameters: {'animeId': animeId, 'page': page, 'size': size},
    );

    return switch (response) {
      ApiSuccess<Map<String, dynamic>>(:final data) => ApiSuccess(
        PagedResult.fromJson(data, EpisodeSummaryModel.fromJson),
      ),
      ApiFailure<Map<String, dynamic>> failure => ApiFailure(
        failure.error,
        failure.statusCode,
      ),
    };
  }

  /// Loads one page of every episode, newest release first.
  ///
  /// The order is the broadcast date of the episode, not the date of its platform releases.
  Future<ApiResult<PagedResult<LatestEpisodeModel>>> findLatest({
    int page = 1,
    int size = 20,
  }) async {
    final response = await _httpClient.get<Map<String, dynamic>>(
      'v1/episodes/latest',
      protoSchema: pageSchema(latestEpisodeModelProtoSchema),
      queryParameters: {'page': page, 'size': size},
    );

    return switch (response) {
      ApiSuccess<Map<String, dynamic>>(:final data) => ApiSuccess(
        PagedResult.fromJson(data, LatestEpisodeModel.fromJson),
      ),
      ApiFailure<Map<String, dynamic>> failure => ApiFailure(
        failure.error,
        failure.statusCode,
      ),
    };
  }

  /// Loads everything the database knows about one episode.
  Future<ApiResult<EpisodeDetailModel>> findById(String id) async {
    final response = await _httpClient.get<Map<String, dynamic>>(
      'v1/episodes/$id',
      protoSchema: episodeDetailModelProtoSchema,
    );

    return switch (response) {
      ApiSuccess<Map<String, dynamic>>(:final data) =>
        ApiSuccess<EpisodeDetailModel>(EpisodeDetailModel.fromJson(data)),
      ApiFailure<Map<String, dynamic>> failure =>
        ApiFailure<EpisodeDetailModel>(failure.error, failure.statusCode),
    };
  }

  /// Overrides the broadcast date of one episode and marks it as manually managed.
  ///
  /// A manual date is never replaced by a platform harvest until [resetReleaseDate]
  /// releases it.
  Future<ApiResult<EpisodeDetailModel>> updateReleaseDate(
    String id,
    DateTime releaseDateTime,
  ) async {
    final response = await _httpClient.patch<Map<String, dynamic>>(
      'v1/episodes/$id/release-date',
      body: {'releaseDateTime': releaseDateTime.toIso8601String()},
      protoSchema: episodeDetailModelProtoSchema,
    );

    return switch (response) {
      ApiSuccess<Map<String, dynamic>>(:final data) =>
        ApiSuccess<EpisodeDetailModel>(EpisodeDetailModel.fromJson(data)),
      ApiFailure<Map<String, dynamic>> failure =>
        ApiFailure<EpisodeDetailModel>(failure.error, failure.statusCode),
    };
  }

  /// Releases the manual management of the broadcast date of one episode.
  ///
  /// The current date is kept until a platform harvest replaces it.
  Future<ApiResult<EpisodeDetailModel>> resetReleaseDate(String id) async {
    final response = await _httpClient.post<Map<String, dynamic>>(
      'v1/episodes/$id/release-date/reset',
      protoSchema: episodeDetailModelProtoSchema,
    );

    return switch (response) {
      ApiSuccess<Map<String, dynamic>>(:final data) =>
        ApiSuccess<EpisodeDetailModel>(EpisodeDetailModel.fromJson(data)),
      ApiFailure<Map<String, dynamic>> failure =>
        ApiFailure<EpisodeDetailModel>(failure.error, failure.statusCode),
    };
  }

  /// Overrides the broadcast dates of several episodes in a single transaction.
  ///
  /// Every updated episode is flagged as manually managed so platform harvests never replace it.
  Future<ApiResult<BulkReleaseDatesResultModel>> updateReleaseDates(
    Map<String, DateTime> updates,
  ) async {
    final response = await _httpClient.patch<Map<String, dynamic>>(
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
      protoSchema: bulkReleaseDatesResultModelProtoSchema,
    );

    return switch (response) {
      ApiSuccess<Map<String, dynamic>>(:final data) =>
        ApiSuccess<BulkReleaseDatesResultModel>(
          BulkReleaseDatesResultModel.fromJson(data),
        ),
      ApiFailure<Map<String, dynamic>> failure =>
        ApiFailure<BulkReleaseDatesResultModel>(
          failure.error,
          failure.statusCode,
        ),
    };
  }
}
