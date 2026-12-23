import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/network/response_decoder.dart';
import 'package:shikkanime_admin/models/user/admin_auth_model.dart';
import 'package:shikkanime_admin/models/user/admin_user_model.dart';
import 'package:shikkanime_admin/models/user/token_pair_model.dart';

/// Handles administrator authentication and session endpoints.
class AuthRepository {
  static const _authDecoder = ResponseDecoder<AdminAuthModel>(
    fromJson: AdminAuthModel.fromJson,
    fromProtobuf: AdminAuthModel.fromProtobuf,
    fromCbor: AdminAuthModel.fromCbor,
  );
  static const _tokenPairDecoder = ResponseDecoder<TokenPairModel>(
    fromJson: TokenPairModel.fromJson,
    fromProtobuf: TokenPairModel.fromProtobuf,
    fromCbor: TokenPairModel.fromCbor,
  );
  static const _userDecoder = ResponseDecoder<AdminUserModel>(
    fromJson: AdminUserModel.fromJson,
    fromProtobuf: AdminUserModel.fromProtobuf,
    fromCbor: AdminUserModel.fromCbor,
  );

  /// Creates an [AuthRepository] backed by [_httpClient].
  const AuthRepository(this._httpClient);

  final HttpClient _httpClient;

  /// Signs in with [username] and [password] and returns the profile and tokens.
  Future<ApiResult<AdminAuthModel>> login({
    required String username,
    required String password,
  }) => _httpClient.post<AdminAuthModel>(
    'v1/users/login',
    body: {'username': username, 'password': password},
    decoder: _authDecoder,
    authenticated: false,
  );

  /// Exchanges [refreshToken] for a rotated access and refresh token pair.
  Future<ApiResult<TokenPairModel>> refresh(String refreshToken) =>
      _httpClient.post<TokenPairModel>(
        'v1/users/refresh',
        body: {'refreshToken': refreshToken},
        decoder: _tokenPairDecoder,
        authenticated: false,
      );

  /// Loads the profile of the currently authenticated administrator.
  Future<ApiResult<AdminUserModel>> me() =>
      _httpClient.get<AdminUserModel>('v1/users/me', decoder: _userDecoder);

  /// Revokes all active refresh token sessions on the server.
  Future<ApiResult<void>> logout() => _httpClient.post<void>('v1/users/logout');
}
