import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';

part 'token_pair_model.g.dart';

/// Rotated access and refresh JWT pair returned by the refresh endpoint.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class TokenPairModel {
  /// Rotated bearer access JWT.
  final String accessToken;

  /// Rotated refresh JWT.
  final String refreshToken;

  /// Creates a [TokenPairModel] with [accessToken] and [refreshToken].
  const TokenPairModel({required this.accessToken, required this.refreshToken});

  /// Decodes a [TokenPairModel] from a decoded [json] map.
  factory TokenPairModel.fromJson(Map<String, dynamic> json) =>
      _$TokenPairModelFromJson(json);

  /// Decodes a [TokenPairModel] directly from Protobuf [bytes].
  factory TokenPairModel.fromProtobuf(Uint8List bytes) =>
      _$TokenPairModelFromProtobuf(bytes);

  /// Decodes a [TokenPairModel] directly from CBOR [bytes].
  factory TokenPairModel.fromCbor(Uint8List bytes) =>
      _$TokenPairModelFromCbor(bytes);
}
