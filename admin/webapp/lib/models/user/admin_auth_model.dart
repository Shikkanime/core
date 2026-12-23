import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/user/admin_user_model.dart';

part 'admin_auth_model.g.dart';

/// Authentication payload returned after a successful administrator sign-in.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class AdminAuthModel {
  /// Authenticated administrator profile.
  final AdminUserModel user;

  /// Bearer access JWT issued for the session.
  final String accessToken;

  /// Refresh JWT used to rotate the session.
  final String refreshToken;

  /// Creates an [AdminAuthModel] with [user], [accessToken], and [refreshToken].
  const AdminAuthModel({
    required this.user,
    required this.accessToken,
    required this.refreshToken,
  });

  /// Decodes an [AdminAuthModel] from a decoded [json] map.
  factory AdminAuthModel.fromJson(Map<String, dynamic> json) =>
      _$AdminAuthModelFromJson(json);

  /// Decodes an [AdminAuthModel] directly from Protobuf [bytes].
  factory AdminAuthModel.fromProtobuf(Uint8List bytes) =>
      _$AdminAuthModelFromProtobuf(bytes);

  /// Decodes an [AdminAuthModel] directly from CBOR [bytes].
  factory AdminAuthModel.fromCbor(Uint8List bytes) =>
      _$AdminAuthModelFromCbor(bytes);
}
