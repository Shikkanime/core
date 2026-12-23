import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:shikkanime_admin/core/config/env_config.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/response_decoder.dart';
import 'package:shikkanime_admin/core/settings/response_format.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';

/// Single entry point to the administration API.
///
/// Builds the URI from [EnvConfig.apiBaseUrl], enforces [timeout], checks the status and decodes
/// responses directly into typed models using the format selected in [SettingsViewModel]: JSON,
/// Protobuf, or CBOR. Write requests always send a JSON body.
class HttpClient {
  /// Creates an [HttpClient] configured with [_settings] and optional overrides.
  ///
  /// Allows overriding [client], [baseUrl], and [timeout].
  HttpClient(
    this._settings, {
    http.Client? client,
    String? baseUrl,
    this.timeout = const Duration(seconds: 15),
  }) : _client = client ?? http.Client(),
       _baseUrl = baseUrl ?? EnvConfig.apiBaseUrl;

  final SettingsViewModel _settings;
  final http.Client _client;
  final String _baseUrl;

  /// Request timeout applied to every HTTP call.
  final Duration timeout;

  /// Builds the target request URI from [endpoint] and optional [queryParameters].
  Uri _buildUri(String endpoint, [Map<String, Object>? queryParameters]) {
    final baseUri = Uri.parse('$_baseUrl/$endpoint');

    if (queryParameters == null || queryParameters.isEmpty) {
      return baseUri;
    }

    return baseUri.replace(
      queryParameters: queryParameters.map(
        (key, value) => MapEntry(key, value.toString()),
      ),
    );
  }

  /// Decodes the body of [response] using [decoder] according to the active wire format.
  ApiResult<T> _parseBody<T>(
    http.Response response,
    ResponseDecoder<T>? decoder,
  ) {
    try {
      if (decoder != null) {
        final decoded = switch (_settings.format) {
          ResponseFormat.json => decoder.fromJson(
            jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>,
          ),
          ResponseFormat.protobuf => decoder.fromProtobuf(response.bodyBytes),
          ResponseFormat.cbor => decoder.fromCbor(response.bodyBytes),
        };
        return ApiSuccess<T>(decoded);
      }

      final decoded = jsonDecode(utf8.decode(response.bodyBytes));
      if (decoded is! T) {
        return ApiFailure(
          'Invalid response type: expected $T, got ${decoded.runtimeType}',
        );
      }

      return ApiSuccess<T>(decoded);
    } on Exception catch (error) {
      return ApiFailure('Invalid ${_settings.format.name} response: $error');
    }
  }

  /// Dispatches an HTTP [method] request to [uri] with format headers and optional JSON [body].
  Future<http.Response> _send(
    String method,
    Uri uri, {
    Map<String, dynamic>? body,
  }) {
    final headers = <String, String>{
      'Accept': _settings.format.acceptHeader,
      if (body != null) 'Content-Type': 'application/json',
    };
    final encodedBody = body == null ? null : jsonEncode(body);

    return switch (method) {
      'PATCH' => _client.patch(uri, headers: headers, body: encodedBody),
      'POST' => _client.post(uri, headers: headers, body: encodedBody),
      _ => _client.get(uri, headers: headers),
    }.timeout(timeout);
  }

  /// Executes an HTTP [method] request for [endpoint] and decodes the response with [decoder].
  ///
  /// Appends [queryParameters] and encodes [body] as JSON when present.
  Future<ApiResult<T>> _request<T>(
    String method,
    String endpoint, {
    Map<String, Object>? queryParameters,
    Map<String, dynamic>? body,
    ResponseDecoder<T>? decoder,
  }) async {
    final uri = _buildUri(endpoint, queryParameters);

    try {
      final response = await _send(method, uri, body: body);

      if (response.statusCode < 200 || response.statusCode >= 300) {
        return ApiFailure(response.reasonPhrase, response.statusCode);
      }

      return _parseBody<T>(response, decoder);
    } on Exception catch (error) {
      return ApiFailure(error.toString());
    }
  }

  /// Sends a GET request to [endpoint] with optional [queryParameters] and decodes with [decoder].
  Future<ApiResult<T>> get<T>(
    String endpoint, {
    Map<String, Object>? queryParameters,
    ResponseDecoder<T>? decoder,
  }) => _request<T>(
    'GET',
    endpoint,
    queryParameters: queryParameters,
    decoder: decoder,
  );

  /// Sends a PATCH request to [endpoint] with a JSON [body] and decodes with [decoder].
  Future<ApiResult<T>> patch<T>(
    String endpoint, {
    Map<String, dynamic>? body,
    ResponseDecoder<T>? decoder,
  }) => _request<T>(
    'PATCH',
    endpoint,
    body: body,
    decoder: decoder,
  );

  /// Sends a POST request to [endpoint] with an optional JSON [body] and decodes with [decoder].
  Future<ApiResult<T>> post<T>(
    String endpoint, {
    Map<String, dynamic>? body,
    ResponseDecoder<T>? decoder,
  }) => _request<T>(
    'POST',
    endpoint,
    body: body,
    decoder: decoder,
  );
}
