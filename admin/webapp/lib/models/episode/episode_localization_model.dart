import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/content_locale.dart';

part 'episode_localization_model.g.dart';

/// One localized text of an episode.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class EpisodeLocalizationModel {
  /// Language and region of this localized text.
  @JsonKey(unknownEnumValue: ContentLocale.unknown)
  final ContentLocale locale;

  /// Localized episode title, or `null` when absent.
  final String? title;

  /// Localized episode synopsis, or `null` when absent.
  final String? description;

  /// Creates an [EpisodeLocalizationModel] for [locale] with optional [title] and [description].
  const EpisodeLocalizationModel(this.locale, this.title, this.description);

  /// Decodes an [EpisodeLocalizationModel] from a decoded [json] map.
  factory EpisodeLocalizationModel.fromJson(Map<String, dynamic> json) =>
      _$EpisodeLocalizationModelFromJson(json);

  /// Decodes an [EpisodeLocalizationModel] directly from Protobuf [bytes].
  factory EpisodeLocalizationModel.fromProtobuf(Uint8List bytes) =>
      _$EpisodeLocalizationModelFromProtobuf(bytes);

  /// Decodes an [EpisodeLocalizationModel] directly from CBOR [bytes].
  factory EpisodeLocalizationModel.fromCbor(Uint8List bytes) =>
      _$EpisodeLocalizationModelFromCbor(bytes);
}
