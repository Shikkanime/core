import 'dart:convert';
import 'dart:typed_data';

import 'package:binary_annotation/binary_annotation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/api_result.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/settings/response_format.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/enums/user_role.dart';
import 'package:shikkanime_admin/models/user/admin_auth_model.dart';
import 'package:shikkanime_admin/models/user/admin_user_model.dart';
import 'package:shikkanime_admin/models/user/token_pair_model.dart';
import 'package:shikkanime_admin/repositories/auth_repository.dart';
import 'package:shikkanime_admin/viewmodels/auth_view_model.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';
import 'package:shikkanime_admin/views/login/login_view.dart';
import 'package:shikkanime_admin/views/shell/admin_shell.dart';

class _FakeTokenProvider implements AuthTokenProvider {
  _FakeTokenProvider({this.token, this.onRefresh});

  String? token;
  final Future<String?> Function()? onRefresh;
  int refreshCalls = 0;
  int unauthorizedCalls = 0;

  @override
  String? get accessToken => token;

  @override
  Future<String?> refreshAccessToken() async {
    refreshCalls++;
    final next = await onRefresh?.call();
    if (next != null) {
      token = next;
    }
    return next;
  }

  @override
  Future<void> onUnauthorized() async {
    unauthorizedCalls++;
  }
}

Uint8List _protoStringField(int fieldNumber, String value) {
  final encoded = utf8.encode(value);
  return Uint8List.fromList([
    (fieldNumber << 3) | 2,
    encoded.length,
    ...encoded,
  ]);
}

Uint8List _protoMessageField(int fieldNumber, Uint8List payload) =>
    Uint8List.fromList([(fieldNumber << 3) | 2, payload.length, ...payload]);

Uint8List _protoUserBytes(String id, String username) => Uint8List.fromList([
  ..._protoStringField(1, id),
  ..._protoStringField(2, username),
  0x18, 0x00, // field 3: UserRole.ADMIN (ordinal 0)
]);

Uint8List _protoTokenPairBytes(String accessToken, String refreshToken) =>
    Uint8List.fromList([
      ..._protoStringField(1, accessToken),
      ..._protoStringField(2, refreshToken),
    ]);

Uint8List _protoAuthBytes(
  String id,
  String username,
  String accessToken,
  String refreshToken,
) => Uint8List.fromList([
  ..._protoMessageField(1, _protoUserBytes(id, username)),
  ..._protoStringField(2, accessToken),
  ..._protoStringField(3, refreshToken),
]);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  group('HttpClient authentication', () {
    test(
      'attaches Bearer token when authenticated and omits when unauthenticated',
      () async {
        final settings = SettingsViewModel();
        await settings.load();
        final seenHeaders = <String?>[];
        final provider = _FakeTokenProvider(token: 'jwt-123');

        final httpClient = HttpClient(
          settings,
          authProvider: provider,
          baseUrl: 'http://test',
          client: MockClient((request) async {
            seenHeaders.add(request.headers['Authorization']);
            return http.Response('{}', 200);
          }),
        );

        await httpClient.get<Map<String, dynamic>>('v1/users/me');
        await httpClient.post<Map<String, dynamic>>(
          'v1/users/login',
          authenticated: false,
        );

        expect(seenHeaders, ['Bearer jwt-123', null]);
      },
    );

    test('handles 204 No Content as ApiSuccess<void>', () async {
      final settings = SettingsViewModel();
      await settings.load();
      final httpClient = HttpClient(
        settings,
        baseUrl: 'http://test',
        client: MockClient((_) async => http.Response('', 204)),
      );

      final result = await httpClient.post<void>('v1/users/logout');

      expect(result, isA<ApiSuccess<void>>());
    });

    test('refreshes once on 401 and replays the original request', () async {
      final settings = SettingsViewModel();
      await settings.load();
      final authHeaders = <String?>[];
      final provider = _FakeTokenProvider(
        token: 'expired-token',
        onRefresh: () async => 'fresh-token',
      );

      final httpClient = HttpClient(
        settings,
        authProvider: provider,
        baseUrl: 'http://test',
        client: MockClient((request) async {
          final auth = request.headers['Authorization'];
          authHeaders.add(auth);
          if (auth == 'Bearer expired-token') {
            return http.Response('', 401);
          }
          return http.Response(jsonEncode({'ok': true}), 200);
        }),
      );

      final result = await httpClient.get<Map<String, dynamic>>('v1/animes');

      expect(result, isA<ApiSuccess<Map<String, dynamic>>>());
      expect(provider.refreshCalls, 1);
      expect(provider.unauthorizedCalls, 0);
      expect(authHeaders, ['Bearer expired-token', 'Bearer fresh-token']);
    });

    test(
      'calls onUnauthorized when refresh fails or replay still returns 401',
      () async {
        final settings = SettingsViewModel();
        await settings.load();
        final failedProvider = _FakeTokenProvider(
          token: 'expired',
          onRefresh: () async => null,
        );
        final failingClient = HttpClient(
          settings,
          authProvider: failedProvider,
          baseUrl: 'http://test',
          client: MockClient((_) async => http.Response('', 401)),
        );

        final failedResult = await failingClient.get<Map<String, dynamic>>(
          'v1/animes',
        );
        expect(failedResult, isA<ApiFailure<Map<String, dynamic>>>());
        expect(failedProvider.unauthorizedCalls, 1);

        final replayFailProvider = _FakeTokenProvider(
          token: 'expired',
          onRefresh: () async => 'still-bad',
        );
        final replayFailClient = HttpClient(
          settings,
          authProvider: replayFailProvider,
          baseUrl: 'http://test',
          client: MockClient((_) async => http.Response('', 401)),
        );

        final replayResult = await replayFailClient.get<Map<String, dynamic>>(
          'v1/animes',
        );
        expect(replayResult, isA<ApiFailure<Map<String, dynamic>>>());
        expect(replayFailProvider.refreshCalls, 1);
        expect(replayFailProvider.unauthorizedCalls, 1);
      },
    );
  });

  group('AuthRepository across wire formats', () {
    for (final format in ResponseFormat.values) {
      test('decodes login, refresh, and me over ${format.name}', () async {
        final settings = SettingsViewModel();
        await settings.load();
        await settings.select(format);

        final client = MockClient((request) async {
          expect(request.headers['Accept'], format.acceptHeader);

          return switch ((request.url.path, format)) {
            ('/v1/users/login', ResponseFormat.json) => http.Response(
              jsonEncode({
                'user': {
                  'id': 'u1',
                  'username': 'admin',
                  'roles': ['ADMIN'],
                },
                'accessToken': 'acc-1',
                'refreshToken': 'ref-1',
              }),
              200,
            ),
            ('/v1/users/login', ResponseFormat.protobuf) => http.Response.bytes(
              _protoAuthBytes('u1', 'admin', 'acc-1', 'ref-1'),
              200,
            ),
            ('/v1/users/login', ResponseFormat.cbor) => http.Response.bytes(
              (CborWriter()
                    ..writeMapHeader(3)
                    ..writeString('user')
                    ..writeMapHeader(3)
                    ..writeString('id')
                    ..writeString('u1')
                    ..writeString('username')
                    ..writeString('admin')
                    ..writeString('roles')
                    ..writeArrayHeader(1)
                    ..writeString('ADMIN')
                    ..writeString('accessToken')
                    ..writeString('acc-1')
                    ..writeString('refreshToken')
                    ..writeString('ref-1'))
                  .toBytes(),
              200,
            ),
            ('/v1/users/refresh', ResponseFormat.json) => http.Response(
              jsonEncode({'accessToken': 'acc-2', 'refreshToken': 'ref-2'}),
              200,
            ),
            ('/v1/users/refresh', ResponseFormat.protobuf) =>
              http.Response.bytes(_protoTokenPairBytes('acc-2', 'ref-2'), 200),
            ('/v1/users/refresh', ResponseFormat.cbor) => http.Response.bytes(
              (CborWriter()
                    ..writeMapHeader(2)
                    ..writeString('accessToken')
                    ..writeString('acc-2')
                    ..writeString('refreshToken')
                    ..writeString('ref-2'))
                  .toBytes(),
              200,
            ),
            ('/v1/users/me', ResponseFormat.json) => http.Response(
              jsonEncode({
                'id': 'u1',
                'username': 'admin',
                'roles': ['ADMIN'],
              }),
              200,
            ),
            ('/v1/users/me', ResponseFormat.protobuf) => http.Response.bytes(
              _protoUserBytes('u1', 'admin'),
              200,
            ),
            _ => http.Response.bytes(
              (CborWriter()
                    ..writeMapHeader(3)
                    ..writeString('id')
                    ..writeString('u1')
                    ..writeString('username')
                    ..writeString('admin')
                    ..writeString('roles')
                    ..writeArrayHeader(1)
                    ..writeString('ADMIN'))
                  .toBytes(),
              200,
            ),
          };
        });

        final repository = AuthRepository(
          HttpClient(settings, client: client, baseUrl: 'http://test'),
        );

        final loginResult = await repository.login(
          username: 'admin',
          password: 'secret',
        );
        expect(loginResult, isA<ApiSuccess<AdminAuthModel>>());
        final auth = (loginResult as ApiSuccess<AdminAuthModel>).data;
        expect(auth.user.id, 'u1');
        expect(auth.user.username, 'admin');
        expect(auth.user.roles, [UserRole.ADMIN]);
        expect(auth.accessToken, 'acc-1');
        expect(auth.refreshToken, 'ref-1');

        final refreshResult = await repository.refresh('ref-1');
        expect(refreshResult, isA<ApiSuccess<TokenPairModel>>());
        final pair = (refreshResult as ApiSuccess<TokenPairModel>).data;
        expect(pair.accessToken, 'acc-2');
        expect(pair.refreshToken, 'ref-2');

        final meResult = await repository.me();
        expect(meResult, isA<ApiSuccess<AdminUserModel>>());
        final user = (meResult as ApiSuccess<AdminUserModel>).data;
        expect(user.id, 'u1');
        expect(user.username, 'admin');
        expect(user.roles, [UserRole.ADMIN]);
      });
    }
  });

  group('AuthViewModel', () {
    test('coalesces concurrent refresh calls into one HTTP request', () async {
      final settings = SettingsViewModel();
      await settings.load();
      var refreshCount = 0;

      final httpClient = HttpClient(
        settings,
        baseUrl: 'http://test',
        client: MockClient((request) async {
          if (request.url.path == '/v1/users/refresh') {
            refreshCount++;
            await Future<void>.delayed(const Duration(milliseconds: 20));
            return http.Response(
              jsonEncode({'accessToken': 'new-acc', 'refreshToken': 'new-ref'}),
              200,
            );
          }
          if (request.headers['Authorization'] == 'Bearer old-acc') {
            return http.Response('', 401);
          }
          return http.Response(jsonEncode({'ok': true}), 200);
        }),
      );
      final auth = AuthViewModel(
        AuthRepository(httpClient),
        initialUser: const AdminUserModel(
          id: 'u1',
          username: 'admin',
          roles: [UserRole.ADMIN],
        ),
        initialAccessToken: 'old-acc',
        initialRefreshToken: 'old-ref',
      );
      httpClient.authProvider = auth;

      final results = await Future.wait([
        httpClient.get<Map<String, dynamic>>('v1/animes'),
        httpClient.get<Map<String, dynamic>>('v1/episodes/latest'),
      ]);

      expect(refreshCount, 1);
      expect(results[0], isA<ApiSuccess<Map<String, dynamic>>>());
      expect(results[1], isA<ApiSuccess<Map<String, dynamic>>>());
      expect(auth.accessToken, 'new-acc');
    });

    test('login persists tokens, restoreSession refreshes expired token, and logout clears', () async {
      final settings = SettingsViewModel();
      await settings.load();
      var logoutCalled = false;

      final httpClient = HttpClient(
        settings,
        baseUrl: 'http://test',
        client: MockClient((request) async {
          if (request.url.path == '/v1/users/login') {
            return http.Response(
              jsonEncode({
                'user': {
                  'id': 'u1',
                  'username': 'admin',
                  'roles': ['ADMIN'],
                },
                'accessToken': 'expired-acc',
                'refreshToken': 'valid-ref',
              }),
              200,
            );
          }
          if (request.url.path == '/v1/users/me') {
            if (request.headers['Authorization'] == 'Bearer expired-acc') {
              return http.Response('', 401);
            }
            return http.Response(
              jsonEncode({
                'id': 'u1',
                'username': 'admin',
                'roles': ['ADMIN'],
              }),
              200,
            );
          }
          if (request.url.path == '/v1/users/refresh') {
            return http.Response(
              jsonEncode({
                'accessToken': 'renewed-acc',
                'refreshToken': 'renewed-ref',
              }),
              200,
            );
          }
          if (request.url.path == '/v1/users/logout') {
            logoutCalled = true;
            return http.Response('', 204);
          }
          return http.Response('', 404);
        }),
      );

      final repository = AuthRepository(httpClient);
      final first = AuthViewModel(repository);
      httpClient.authProvider = first;

      final loggedIn = await first.login(username: 'admin', password: 'secret');
      expect(loggedIn, isTrue);
      expect(first.isAuthenticated, isTrue);

      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getString('auth_access_token'), 'expired-acc');
      expect(prefs.getString('auth_refresh_token'), 'valid-ref');

      final restored = AuthViewModel(repository);
      httpClient.authProvider = restored;
      await restored.restoreSession();

      expect(restored.isInitialized, isTrue);
      expect(restored.isAuthenticated, isTrue);
      expect(restored.accessToken, 'renewed-acc');
      expect(restored.user?.username, 'admin');

      await restored.logout();
      expect(logoutCalled, isTrue);
      expect(restored.isAuthenticated, isFalse);
      expect(prefs.getString('auth_access_token'), isNull);
      expect(prefs.getString('auth_refresh_token'), isNull);
    });

    test('restoreSession clears invalid persisted tokens', () async {
      SharedPreferences.setMockInitialValues({
        'auth_access_token': 'stale-acc',
        'auth_refresh_token': 'stale-ref',
      });
      final settings = SettingsViewModel();
      await settings.load();
      final httpClient = HttpClient(
        settings,
        baseUrl: 'http://test',
        client: MockClient((_) async => http.Response('', 401)),
      );
      final auth = AuthViewModel(AuthRepository(httpClient));
      httpClient.authProvider = auth;

      await auth.restoreSession();

      expect(auth.isInitialized, isTrue);
      expect(auth.isAuthenticated, isFalse);
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getString('auth_access_token'), isNull);
      expect(prefs.getString('auth_refresh_token'), isNull);
    });
  });

  group('LoginView and AdminShell widgets', () {
    testWidgets(
      'validates required fields, shows invalid credentials, and signs in',
      (tester) async {
        final settings = SettingsViewModel();
        await settings.load();
        final httpClient = HttpClient(
          settings,
          baseUrl: 'http://test',
          client: MockClient((request) async {
            final body = jsonDecode(request.body) as Map<String, dynamic>;
            if (body['password'] == 'wrong') {
              return http.Response(
                jsonEncode({'message': 'Invalid username or password'}),
                400,
              );
            }
            return http.Response(
              jsonEncode({
                'user': {
                  'id': 'u1',
                  'username': body['username'],
                  'roles': ['ADMIN'],
                },
                'accessToken': 'acc',
                'refreshToken': 'ref',
              }),
              200,
            );
          }),
        );
        final auth = AuthViewModel(AuthRepository(httpClient));
        httpClient.authProvider = auth;

        await tester.pumpWidget(
          ChangeNotifierProvider.value(
            value: auth,
            child: MaterialApp(
              localizationsDelegates: const [
                ...GlobalMaterialLocalizations.delegates,
                ...AppLocalizations.localizationsDelegates,
              ],
              supportedLocales: AppLocalizations.supportedLocales,
              home: const LoginView(),
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.byType(FilledButton));
        await tester.pumpAndSettle();
        expect(find.text('Username is required'), findsOneWidget);
        expect(find.text('Password is required'), findsOneWidget);

        await tester.enterText(find.byType(TextFormField).first, 'admin');
        await tester.enterText(find.byType(TextFormField).last, 'wrong');
        await tester.tap(find.byType(FilledButton));
        await tester.pumpAndSettle();
        expect(find.text('Invalid username or password'), findsOneWidget);
        expect(auth.isAuthenticated, isFalse);

        await tester.enterText(find.byType(TextFormField).last, 'secret');
        await tester.tap(find.byType(FilledButton));
        await tester.pumpAndSettle();
        expect(auth.isAuthenticated, isTrue);
        expect(auth.user?.username, 'admin');
      },
    );

    testWidgets('AdminShell shows signed-in user and logs out on click', (
      tester,
    ) async {
      final settings = SettingsViewModel();
      await settings.load();
      var logoutCalled = false;
      final httpClient = HttpClient(
        settings,
        baseUrl: 'http://test',
        client: MockClient((request) async {
          if (request.url.path == '/v1/users/logout') {
            logoutCalled = true;
            return http.Response('', 204);
          }
          return http.Response('', 200);
        }),
      );
      final auth = AuthViewModel(
        AuthRepository(httpClient),
        initialUser: const AdminUserModel(
          id: 'u1',
          username: 'superadmin',
          roles: [UserRole.ADMIN],
        ),
        initialAccessToken: 'acc',
        initialRefreshToken: 'ref',
      );
      httpClient.authProvider = auth;

      await tester.pumpWidget(
        ChangeNotifierProvider.value(
          value: auth,
          child: MaterialApp(
            localizationsDelegates: const [
              ...GlobalMaterialLocalizations.delegates,
              ...AppLocalizations.localizationsDelegates,
            ],
            supportedLocales: AppLocalizations.supportedLocales,
            home: const AdminShell(
              location: '/animes',
              child: SizedBox.shrink(),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Signed in as superadmin'), findsOneWidget);
      await tester.tap(find.text('Sign out'));
      await tester.pumpAndSettle();

      expect(logoutCalled, isTrue);
      expect(auth.isAuthenticated, isFalse);
    });
  });
}
