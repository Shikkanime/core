import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/network/response_decoder.dart';
import 'package:shikkanime_admin/models/anime/anime_detail_model.dart';
import 'package:shikkanime_admin/models/anime/anime_summary_model.dart';
import 'package:shikkanime_admin/models/enums/image_type.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/models/paged_result.dart';

/// Reads the stored anime catalog.
class AnimeRepository {
  static const _summaryDecoder = ResponseDecoder<AnimeSummaryModel>(
    fromJson: AnimeSummaryModel.fromJson,
    fromProtobuf: AnimeSummaryModel.fromProtobuf,
    fromCbor: AnimeSummaryModel.fromCbor,
  );
  static const _detailDecoder = ResponseDecoder<AnimeDetailModel>(
    fromJson: AnimeDetailModel.fromJson,
    fromProtobuf: AnimeDetailModel.fromProtobuf,
    fromCbor: AnimeDetailModel.fromCbor,
  );
  static const _imageDecoder = ResponseDecoder<ImageModel>(
    fromJson: ImageModel.fromJson,
    fromProtobuf: ImageModel.fromProtobuf,
    fromCbor: ImageModel.fromCbor,
  );

  /// Creates an [AnimeRepository] backed by [_httpClient].
  const AnimeRepository(this._httpClient);

  final HttpClient _httpClient;

  /// Loads one page of the catalog matching [search], bounded by [page] and [size].
  Future<ApiResult<PagedResult<AnimeSummaryModel>>> findPage({
    int page = 1,
    int size = 20,
    String? search,
  }) => _httpClient.get<PagedResult<AnimeSummaryModel>>(
    'v1/animes',
    decoder: ResponseDecoder.paged(_summaryDecoder),
    queryParameters: {
      'page': page,
      'size': size,
      if (search != null && search.isNotEmpty) 'search': search,
    },
  );

  /// Loads the full detail of the anime identified by [id].
  Future<ApiResult<AnimeDetailModel>> findById(String id) =>
      _httpClient.get<AnimeDetailModel>(
        'v1/animes/$id',
        decoder: _detailDecoder,
      );

  /// Overrides the [type] artwork of [animeId] with [url] and marks it manual.
  Future<ApiResult<ImageModel>> updateImage(
    String animeId,
    ImageType type,
    String url,
  ) => _httpClient.patch<ImageModel>(
    'v1/animes/$animeId/images/${type.name}',
    body: {'url': url},
    decoder: _imageDecoder,
  );

  /// Releases the manual management of the [type] artwork on [animeId].
  Future<ApiResult<ImageModel>> resetImage(String animeId, ImageType type) =>
      _httpClient.post<ImageModel>(
        'v1/animes/$animeId/images/${type.name}/reset',
        decoder: _imageDecoder,
      );
}
