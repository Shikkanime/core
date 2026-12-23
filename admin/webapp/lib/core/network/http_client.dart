import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:shikkanime_admin/core/config/env_config.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/response_decoder.dart';
import 'package:shikkanime_admin/core/settings/response_format.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';

/// Supplies bearer credentials and reacts to HTTP 401 responses for [HttpClient].
abstract interface class AuthTokenProvider {
  /// Returns the current access token, or `null` when signed out.
  String? get accessToken;

  /// Attempts to rotate the session and return a fresh access token.
  ///
  /// Implementations should coalesce concurrent calls so simultaneous 401 responses trigger a
  /// single refresh request.
  Future<String?> refreshAccessToken();

  /// Called when a request remains unauthorized after a refresh attempt fails.
  Future<void> onUnauthorized();
}

/// Single entry point to the administration API.
///
/// Builds the URI from [EnvConfig.apiBaseUrl], enforces [timeout], attaches bearer credentials
/// when [authProvider] exposes a token, retries once after refreshing on HTTP 401, and decodes
/// responses directly into typed models using the format selected in [SettingsViewModel]: JSON,
/// Protobuf, or CBOR. Write requests always send a JSON body.
class HttpClient {
  /// Creates an [HttpClient] configured with [_settings] and optional overrides.
  ///
  /// Allows overriding [client], [baseUrl], [authProvider], and [timeout].
  HttpClient(
    this._settings, {
    http.Client? client,
    String? baseUrl,
    this.authProvider,
    this.timeout = const Duration(seconds: 15),
  }) : _client = client ?? http.Client(),
       _baseUrl = baseUrl ?? EnvConfig.apiBaseUrl;

  final SettingsViewModel _settings;
  final http.Client _client;
  final String _baseUrl;

  /// Request timeout applied to every HTTP call.
  final Duration timeout;

  /// Optional credential provider wired once the authentication view model is constructed.
  AuthTokenProvider? authProvider;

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
    if ((response.statusCode == 204 || response.bodyBytes.isEmpty) &&
        null is T) {
      return ApiSuccess<T>(null as T);
    }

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

  /// Dispatches an HTTP [method] request to [uri] with auth and format headers.
  ///
  /// Encodes [body] as JSON when present, attaches bearer credentials when [authenticated] is
  /// `true`, and prefers [overrideToken] over the provider's current token.
  Future<http.Response> _send(
    String method,
    Uri uri, {
    Map<String, dynamic>? body,
    required bool authenticated,
    String? overrideToken,
  }) {
    final token = authenticated
        ? (overrideToken ?? authProvider?.accessToken)
        : null;
    final headers = <String, String>{
      'Accept': _settings.format.acceptHeader,
      if (body != null) 'Content-Type': 'application/json',
      if (token != null && token.isNotEmpty) 'Authorization': 'Bearer $token',
    };
    final encodedBody = body == null ? null : jsonEncode(body);

    return switch (method) {
      'PATCH' => _client.patch(uri, headers: headers, body: encodedBody),
      'POST' => _client.post(uri, headers: headers, body: encodedBody),
      _ => _client.get(uri, headers: headers),
    }.timeout(timeout);
  }

  /// Executes an HTTP [method] request for [endpoint], retrying once on token refresh.
  ///
  /// Appends [queryParameters], encodes [body] as JSON when present, decodes responses with
  /// [decoder], and attaches bearer credentials when [authenticated] is `true`.
  Future<ApiResult<T>> _request<T>(
    String method,
    String endpoint, {
    Map<String, Object>? queryParameters,
    Map<String, dynamic>? body,
    ResponseDecoder<T>? decoder,
    bool authenticated = true,
  }) async {
    final uri = _buildUri(endpoint, queryParameters);

    try {
      var response = await _send(
        method,
        uri,
        body: body,
        authenticated: authenticated,
      );

      final provider = authProvider;
      if (response.statusCode == 401 && authenticated && provider != null) {
        final refreshed = await provider.refreshAccessToken();
        if (refreshed != null && refreshed.isNotEmpty) {
          response = await _send(
            method,
            uri,
            body: body,
            authenticated: true,
            overrideToken: refreshed,
          );
        }

        if (response.statusCode == 401) {
          await provider.onUnauthorized();
          return ApiFailure(response.reasonPhrase, response.statusCode);
        }
      }

      if (response.statusCode < 200 || response.statusCode >= 300) {
        return ApiFailure(response.reasonPhrase, response.statusCode);
      }

      return _parseBody<T>(response, decoder);
    } on Exception catch (error) {
      return ApiFailure(error.toString());
    }
  }

  /// Sends a GET request to [endpoint] with optional [queryParameters] and decodes with [decoder].
  ///
  /// Attaches bearer credentials when [authenticated] is `true`.
  Future<ApiResult<T>> get<T>(
    String endpoint, {
    Map<String, Object>? queryParameters,
    ResponseDecoder<T>? decoder,
    bool authenticated = true,
  }) => _request<T>(
    'GET',
    endpoint,
    queryParameters: queryParameters,
    decoder: decoder,
    authenticated: authenticated,
  );

  /// Sends a PATCH request to [endpoint] with a JSON [body] and decodes with [decoder].
  ///
  /// Attaches bearer credentials when [authenticated] is `true`.
  Future<ApiResult<T>> patch<T>(
    String endpoint, {
    Map<String, dynamic>? body,
    ResponseDecoder<T>? decoder,
    bool authenticated = true,
  }) => _request<T>(
    'PATCH',
    endpoint,
    body: body,
    decoder: decoder,
    authenticated: authenticated,
  );

  /// Sends a POST request to [endpoint] with an optional JSON [body] and decodes with [decoder].
  ///
  /// Attaches bearer credentials when [authenticated] is `true`.
  Future<ApiResult<T>> post<T>(
    String endpoint, {
    Map<String, dynamic>? body,
    ResponseDecoder<T>? decoder,
    bool authenticated = true,
  }) => _request<T>(
    'POST',
    endpoint,
    body: body,
    decoder: decoder,
    authenticated: authenticated,
  );
}
