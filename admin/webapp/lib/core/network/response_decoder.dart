import 'dart:typed_data';

import 'package:shikkanime_admin/models/paged_result.dart';

/// Bundles the JSON, Protobuf, and CBOR decoders for a typed API payload.
class ResponseDecoder<T> {
  /// Creates a [ResponseDecoder] with [fromJson], [fromProtobuf], and [fromCbor].
  const ResponseDecoder({
    required this.fromJson,
    required this.fromProtobuf,
    required this.fromCbor,
  });

  /// Builds a [ResponseDecoder] for a [PagedResult] wrapping [element].
  static ResponseDecoder<PagedResult<E>> paged<E>(ResponseDecoder<E> element) =>
      ResponseDecoder<PagedResult<E>>(
        fromJson: (json) => PagedResult.fromJson(json, element.fromJson),
        fromProtobuf: (bytes) =>
            PagedResult.fromProtobuf(bytes, element.fromProtobuf),
        fromCbor: (bytes) => PagedResult.fromCbor(bytes, element.fromCbor),
      );

  /// Decodes a payload from a parsed JSON object map.
  final T Function(Map<String, dynamic>) fromJson;

  /// Decodes a payload directly from Protobuf wire bytes.
  final T Function(Uint8List) fromProtobuf;

  /// Decodes a payload directly from CBOR wire bytes.
  final T Function(Uint8List) fromCbor;
}
