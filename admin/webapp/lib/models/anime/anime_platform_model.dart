import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/core/network/proto/annotations.dart';
import 'package:shikkanime_admin/models/enums/platform.dart';

part 'anime_platform_model.g.dart';

@ProtoMessage()
@JsonSerializable(createToJson: false)
/// Source link of an anime on a streaming platform.
class AnimePlatformModel {
  @JsonKey(unknownEnumValue: Platform.unknown)
  final Platform platform;
  final String platformId;
  final String? url;

  const AnimePlatformModel(this.platform, this.platformId, [this.url]);

  factory AnimePlatformModel.fromJson(Map<String, dynamic> json) =>
      _$AnimePlatformModelFromJson(json);
}
