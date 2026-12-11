// GENERATED CODE - DO NOT MODIFY BY HAND

part of 'anime_detail_model.dart';

// **************************************************************************
// JsonSerializableGenerator
// **************************************************************************

AnimeDetailModel _$AnimeDetailModelFromJson(
  Map<String, dynamic> json,
) => AnimeDetailModel(
  json['id'] as String,
  json['normalizedTitle'] as String,
  json['createdAt'] == null
      ? null
      : DateTime.parse(json['createdAt'] as String),
  json['updatedAt'] == null
      ? null
      : DateTime.parse(json['updatedAt'] as String),
  (json['localizations'] as List<dynamic>)
      .map((e) => AnimeLocalizationModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['platforms'] as List<dynamic>)
      .map((e) => AnimePlatformModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['images'] as List<dynamic>)
      .map((e) => ImageModel.fromJson(e as Map<String, dynamic>))
      .toList(),
  (json['metadataLinks'] as List<dynamic>?)
          ?.map((e) => MetadataLinkModel.fromJson(e as Map<String, dynamic>))
          .toList() ??
      [],
  $enumDecodeNullable(
    _$AgeRatingEnumMap,
    json['ageRating'],
    unknownValue: AgeRating.unknown,
  ),
  json['studio'] as String?,
  (json['genres'] as List<dynamic>?)
          ?.map(
            (e) => $enumDecode(_$GenreEnumMap, e, unknownValue: Genre.unknown),
          )
          .toList() ??
      [],
);

const _$AgeRatingEnumMap = {
  AgeRating.ALL: 'ALL',
  AgeRating.AGE_10: 'AGE_10',
  AgeRating.AGE_12: 'AGE_12',
  AgeRating.AGE_16: 'AGE_16',
  AgeRating.AGE_18: 'AGE_18',
  AgeRating.unknown: 'unknown',
};

const _$GenreEnumMap = {
  Genre.ACTION: 'ACTION',
  Genre.ADVENTURE: 'ADVENTURE',
  Genre.COMEDY: 'COMEDY',
  Genre.DRAMA: 'DRAMA',
  Genre.ECCHI: 'ECCHI',
  Genre.FANTASY: 'FANTASY',
  Genre.HAREM: 'HAREM',
  Genre.HISTORICAL: 'HISTORICAL',
  Genre.HORROR: 'HORROR',
  Genre.ISEKAI: 'ISEKAI',
  Genre.JOSEI: 'JOSEI',
  Genre.KIDS: 'KIDS',
  Genre.MARTIAL_ARTS: 'MARTIAL_ARTS',
  Genre.MECHA: 'MECHA',
  Genre.MILITARY: 'MILITARY',
  Genre.MUSIC: 'MUSIC',
  Genre.MYSTERY: 'MYSTERY',
  Genre.PSYCHOLOGICAL: 'PSYCHOLOGICAL',
  Genre.ROMANCE: 'ROMANCE',
  Genre.SCHOOL: 'SCHOOL',
  Genre.SCI_FI: 'SCI_FI',
  Genre.SEINEN: 'SEINEN',
  Genre.SHOJO: 'SHOJO',
  Genre.SHONEN: 'SHONEN',
  Genre.SLICE_OF_LIFE: 'SLICE_OF_LIFE',
  Genre.SPORTS: 'SPORTS',
  Genre.SUPERNATURAL: 'SUPERNATURAL',
  Genre.THRILLER: 'THRILLER',
  Genre.unknown: 'unknown',
};
