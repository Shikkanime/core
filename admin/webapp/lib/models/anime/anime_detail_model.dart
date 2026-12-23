import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/anime/anime_localization_model.dart';
import 'package:shikkanime_admin/models/anime/anime_platform_model.dart';
import 'package:shikkanime_admin/models/enums/age_rating.dart';
import 'package:shikkanime_admin/models/enums/genre.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/models/metadata/metadata_link_model.dart';
import 'package:shikkanime_admin/models/shikk_model.dart';

part 'anime_detail_model.g.dart';

/// Full administration view of one anime.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class AnimeDetailModel implements ShikkModel {
  @override
  final String id;

  /// Normalized title used for searching and sorting.
  final String normalizedTitle;
  @override
  final DateTime? createdAt;
  @override
  final DateTime? updatedAt;

  /// Localized titles and descriptions available for this anime.
  final List<AnimeLocalizationModel> localizations;

  /// Streaming platform listings linked to this anime.
  final List<AnimePlatformModel> platforms;

  /// Artwork rows associated with this anime.
  final List<ImageModel> images;

  /// Links to the external metadata platforms, empty when none was resolved.
  @JsonKey(defaultValue: <MetadataLinkModel>[])
  final List<MetadataLinkModel> metadataLinks;

  /// Content age rating, or `null` when unavailable.
  @JsonKey(unknownEnumValue: AgeRating.unknown)
  final AgeRating? ageRating;

  /// Genres assigned to this anime.
  @JsonKey(defaultValue: <Genre>[], unknownEnumValue: Genre.unknown)
  final List<Genre> genres;

  /// Creates an [AnimeDetailModel] with [id], [normalizedTitle], [createdAt],
  /// [updatedAt], [localizations], [platforms], [images], [metadataLinks],
  /// optional [ageRating], and [genres].
  const AnimeDetailModel(
    this.id,
    this.normalizedTitle,
    this.createdAt,
    this.updatedAt,
    this.localizations,
    this.platforms,
    this.images,
    this.metadataLinks, [
    this.ageRating,
    this.genres = const <Genre>[],
  ]);

  /// Decodes an [AnimeDetailModel] from a decoded [json] map.
  factory AnimeDetailModel.fromJson(Map<String, dynamic> json) =>
      _$AnimeDetailModelFromJson(json);

  /// Decodes an [AnimeDetailModel] directly from Protobuf [bytes].
  factory AnimeDetailModel.fromProtobuf(Uint8List bytes) =>
      _$AnimeDetailModelFromProtobuf(bytes);

  /// Decodes an [AnimeDetailModel] directly from CBOR [bytes].
  factory AnimeDetailModel.fromCbor(Uint8List bytes) =>
      _$AnimeDetailModelFromCbor(bytes);
}
