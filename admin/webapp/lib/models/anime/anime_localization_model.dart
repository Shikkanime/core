import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/content_locale.dart';

part 'anime_localization_model.g.dart';

/// One localized text of an anime.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class AnimeLocalizationModel {
  /// Language and region of this localized text.
  @JsonKey(unknownEnumValue: ContentLocale.unknown)
  final ContentLocale locale;

  /// Localized title, or `null` when absent.
  final String? title;

  /// Localized synopsis, or `null` when absent.
  final String? description;

  /// Creates an [AnimeLocalizationModel] for [locale] with optional [title] and [description].
  const AnimeLocalizationModel(this.locale, this.title, this.description);

  /// Decodes an [AnimeLocalizationModel] from a decoded [json] map.
  factory AnimeLocalizationModel.fromJson(Map<String, dynamic> json) =>
      _$AnimeLocalizationModelFromJson(json);

  /// Decodes an [AnimeLocalizationModel] directly from Protobuf [bytes].
  factory AnimeLocalizationModel.fromProtobuf(Uint8List bytes) =>
      _$AnimeLocalizationModelFromProtobuf(bytes);

  /// Decodes an [AnimeLocalizationModel] directly from CBOR [bytes].
  factory AnimeLocalizationModel.fromCbor(Uint8List bytes) =>
      _$AnimeLocalizationModelFromCbor(bytes);
}
