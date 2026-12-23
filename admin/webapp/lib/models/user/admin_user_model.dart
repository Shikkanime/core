import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/models/enums/user_role.dart';

part 'admin_user_model.g.dart';

/// Authenticated administrator profile returned by the admin API.
@BinarySerializable(createToProtobuf: false, createToCbor: false)
@JsonSerializable(createToJson: false)
class AdminUserModel {
  /// Unique identifier of the administrator.
  final String id;

  /// Administrator username, or `null` when absent.
  final String? username;

  /// Roles granted to the administrator.
  @JsonKey(defaultValue: [], unknownEnumValue: UserRole.unknown)
  final List<UserRole> roles;

  /// Creates an [AdminUserModel] with [id], optional [username], and [roles].
  const AdminUserModel({
    required this.id,
    this.username,
    this.roles = const [],
  });

  /// Decodes an [AdminUserModel] from a decoded [json] map.
  factory AdminUserModel.fromJson(Map<String, dynamic> json) =>
      _$AdminUserModelFromJson(json);

  /// Decodes an [AdminUserModel] directly from Protobuf [bytes].
  factory AdminUserModel.fromProtobuf(Uint8List bytes) =>
      _$AdminUserModelFromProtobuf(bytes);

  /// Decodes an [AdminUserModel] directly from CBOR [bytes].
  factory AdminUserModel.fromCbor(Uint8List bytes) =>
      _$AdminUserModelFromCbor(bytes);
}
