import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/models/user/admin_auth_model.dart';
import 'package:shikkanime_admin/models/user/admin_user_model.dart';
import 'package:shikkanime_admin/models/user/token_pair_model.dart';
import 'package:shikkanime_admin/repositories/auth_repository.dart';

/// User-facing authentication error codes rendered through localization.
enum AuthError { invalidCredentials, sessionExpired, networkError }

/// Application-wide authentication state and single-flight JWT refresh coordinator.
///
/// Tokens are persisted in `SharedPreferences` so reloads restore the session without prompting
/// again. Token values and passwords are never logged.
class AuthViewModel extends ChangeNotifier implements AuthTokenProvider {
  static const _accessTokenKey = 'auth_access_token';
  static const _refreshTokenKey = 'auth_refresh_token';

  /// Creates an [AuthViewModel] backed by [_repository] with optional
  /// [initialUser], [initialAccessToken], and [initialRefreshToken] for tests.
  AuthViewModel(
    this._repository, {
    AdminUserModel? initialUser,
    String? initialAccessToken,
    String? initialRefreshToken,
  }) : _user = initialUser,
       _accessToken = initialAccessToken,
       _refreshToken = initialRefreshToken,
       _initialized = initialUser != null && initialAccessToken != null;

  final AuthRepository _repository;

  AdminUserModel? _user;
  String? _accessToken;
  String? _refreshToken;
  bool _initialized;
  bool _isLoading = false;
  AuthError? _error;
  Future<String?>? _refreshInFlight;

  /// Currently authenticated administrator, or `null` when signed out.
  AdminUserModel? get user => _user;

  @override
  String? get accessToken => _accessToken;

  /// Whether a valid administrator session is currently active.
  bool get isAuthenticated =>
      _user != null && _accessToken != null && _accessToken!.isNotEmpty;

  /// Whether initial session restoration has completed.
  bool get isInitialized => _initialized;

  /// Whether a login request is currently in flight.
  bool get isLoading => _isLoading;

  /// Last authentication failure code to display, or `null` when clear.
  AuthError? get error => _error;

  /// Restores any persisted token pair and validates it against `GET /v1/users/me`.
  ///
  /// When the stored access token has expired but a refresh token is still valid, [HttpClient]
  /// refreshes the session transparently during the `me` call.
  Future<void> restoreSession() async {
    try {
      final preferences = await SharedPreferences.getInstance();
      _accessToken = preferences.getString(_accessTokenKey);
      _refreshToken = preferences.getString(_refreshTokenKey);
    } on Exception catch (error) {
      debugPrint('Unable to read persisted session state: $error');
      _accessToken = null;
      _refreshToken = null;
    }

    final hasAccess = _accessToken != null && _accessToken!.isNotEmpty;
    final hasRefresh = _refreshToken != null && _refreshToken!.isNotEmpty;

    if (hasAccess || hasRefresh) {
      final result = await _repository.me();
      switch (result) {
        case ApiSuccess<AdminUserModel>(:final data):
          _user = data;
          _error = null;
        case ApiFailure<AdminUserModel>():
          await _clearTokens();
          _user = null;
      }
    }

    _initialized = true;
    notifyListeners();
  }

  /// Signs in with [username] and [password] and persists the issued token pair.
  ///
  /// Returns `true` on success or `false` after populating [error].
  Future<bool> login({
    required String username,
    required String password,
  }) async {
    _isLoading = true;
    _error = null;
    notifyListeners();

    final result = await _repository.login(
      username: username.trim(),
      password: password,
    );

    _isLoading = false;

    switch (result) {
      case ApiSuccess<AdminAuthModel>(:final data):
        _user = data.user;
        _accessToken = data.accessToken;
        _refreshToken = data.refreshToken;
        await _persistTokens(data.accessToken, data.refreshToken);
        notifyListeners();
        return true;
      case ApiFailure<AdminAuthModel>(:final statusCode):
        _error = statusCode == 400 || statusCode == 401
            ? AuthError.invalidCredentials
            : AuthError.networkError;
        notifyListeners();
        return false;
    }
  }

  @override
  Future<String?> refreshAccessToken() {
    final inFlight = _refreshInFlight;
    if (inFlight != null) return inFlight;

    final currentRefresh = _refreshToken;
    if (currentRefresh == null || currentRefresh.isEmpty) {
      return Future.value(null);
    }

    final future = _performRefresh(currentRefresh);
    _refreshInFlight = future;
    return future.whenComplete(() {
      if (identical(_refreshInFlight, future)) {
        _refreshInFlight = null;
      }
    });
  }

  /// Exchanges [refreshToken] for a rotated token pair and persists it on success.
  Future<String?> _performRefresh(String refreshToken) async {
    final result = await _repository.refresh(refreshToken);
    return switch (result) {
      ApiSuccess<TokenPairModel>(:final data) => await _storeRefreshedPair(
        data,
      ),
      ApiFailure<TokenPairModel>() => null,
    };
  }

  /// Stores the rotated [pair] in memory and persists it locally.
  Future<String> _storeRefreshedPair(TokenPairModel pair) async {
    _accessToken = pair.accessToken;
    _refreshToken = pair.refreshToken;
    await _persistTokens(pair.accessToken, pair.refreshToken);
    return pair.accessToken;
  }

  @override
  Future<void> onUnauthorized() async {
    final wasAuthenticated = _user != null || _accessToken != null;
    await _clearTokens();
    _user = null;
    if (wasAuthenticated) {
      _error = AuthError.sessionExpired;
    }
    notifyListeners();
  }

  /// Revokes the active session on the backend (best-effort) and clears local credentials.
  Future<void> logout() async {
    if (_accessToken != null && _accessToken!.isNotEmpty) {
      await _repository.logout();
    }

    await _clearTokens();
    _user = null;
    _error = null;
    notifyListeners();
  }

  /// Clears the last authentication error banner if one is shown.
  void clearError() {
    if (_error == null) return;
    _error = null;
    notifyListeners();
  }

  /// Writes [accessToken] and [refreshToken] to persistent storage.
  Future<void> _persistTokens(String accessToken, String refreshToken) async {
    try {
      final preferences = await SharedPreferences.getInstance();
      await preferences.setString(_accessTokenKey, accessToken);
      await preferences.setString(_refreshTokenKey, refreshToken);
    } on Exception catch (error) {
      debugPrint('Unable to persist session tokens: $error');
    }
  }

  /// Removes persisted tokens from memory and local storage.
  Future<void> _clearTokens() async {
    _accessToken = null;
    _refreshToken = null;
    try {
      final preferences = await SharedPreferences.getInstance();
      await preferences.remove(_accessTokenKey);
      await preferences.remove(_refreshTokenKey);
    } on Exception catch (error) {
      debugPrint('Unable to clear persisted session tokens: $error');
    }
  }
}
