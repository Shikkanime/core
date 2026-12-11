import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/core/network/proto/annotations.dart';
import 'package:shikkanime_admin/models/anime/anime_localization_model.dart';
import 'package:shikkanime_admin/models/anime/anime_platform_model.dart';
import 'package:shikkanime_admin/models/enums/age_rating.dart';
import 'package:shikkanime_admin/models/enums/genre.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';
import 'package:shikkanime_admin/models/metadata/metadata_link_model.dart';
import 'package:shikkanime_admin/models/shikk_model.dart';

part 'anime_detail_model.g.dart';

/// Full administration view of one anime.
@ProtoMessage()
@JsonSerializable(createToJson: false)
class AnimeDetailModel implements ShikkModel {
  @override
  final String id;
  final String normalizedTitle;
  @override
  final DateTime? createdAt;
  @override
  final DateTime? updatedAt;
  final List<AnimeLocalizationModel> localizations;
  final List<AnimePlatformModel> platforms;
  final List<ImageModel> images;

  /// Links to the external metadata platforms, empty when none was resolved.
  @JsonKey(defaultValue: <MetadataLinkModel>[])
  final List<MetadataLinkModel> metadataLinks;

  @JsonKey(unknownEnumValue: AgeRating.unknown)
  final AgeRating? ageRating;
  final String? studio;

  @JsonKey(defaultValue: <Genre>[], unknownEnumValue: Genre.unknown)
  final List<Genre> genres;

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
    this.studio,
    this.genres = const <Genre>[],
  ]);

  factory AnimeDetailModel.fromJson(Map<String, dynamic> json) =>
      _$AnimeDetailModelFromJson(json);
}
