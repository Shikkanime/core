import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/enums/user_role.dart';
import 'package:shikkanime_admin/models/user/admin_user_model.dart';
import 'package:shikkanime_admin/repositories/anime_repository.dart';
import 'package:shikkanime_admin/repositories/auth_repository.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/repositories/tracked_show_repository.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/viewmodels/auth_view_model.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';
import 'package:shikkanime_admin/views/episode_detail/episode_detail_view.dart';
import 'package:shikkanime_admin/views/login/login_view.dart';
import 'package:shikkanime_admin/views/tracked_shows/tracked_shows_view.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  /// Pumps the real router over a mocked API: the list endpoints answer an empty page and
  /// the episode detail answers one stored episode.
  Future<({GoRouter router, AuthViewModel auth})> pumpApp(
    WidgetTester tester, {
    bool authenticated = true,
  }) async {
    SharedPreferences.setMockInitialValues({});
    final settings = SettingsViewModel();
    await settings.load();
    final httpClient = HttpClient(
      settings,
      client: MockClient((request) async {
        if (request.url.path == '/v1/users/login') {
          return http.Response(
            jsonEncode({
              'user': {
                'id': 'u1',
                'username': 'admin',
                'roles': ['ADMIN'],
              },
              'accessToken': 'access-token',
              'refreshToken': 'refresh-token',
            }),
            200,
          );
        }
        if (request.url.path == '/v1/users/logout') {
          return http.Response('', 204);
        }
        final body = switch (request.url.path) {
          '/v1/episodes/abc123' =>
            '{"id":"abc123","animeId":"a1","season":1,"episodeType":"EPISODE",'
                '"number":1,"releaseDateTime":"2024-01-01T00:00:00","duration":24,'
                '"localizations":[],"releases":[],"images":[],"metadataLinks":[]}',
          _ =>
            '{"data":[],"page":1,"size":20,"totalPages":0,"totalElements":0}',
        };
        return http.Response(body, 200);
      }),
      baseUrl: 'http://test',
    );
    final authRepository = AuthRepository(httpClient);
    final auth = authenticated
        ? AuthViewModel(
            authRepository,
            initialUser: const AdminUserModel(
              id: 'u1',
              username: 'admin',
              roles: [UserRole.ADMIN],
            ),
            initialAccessToken: 'access-token',
            initialRefreshToken: 'refresh-token',
          )
        : AuthViewModel(authRepository);
    httpClient.authProvider = auth;
    final router = createRouter(auth);

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: settings),
          ChangeNotifierProvider.value(value: auth),
          Provider.value(value: httpClient),
          Provider.value(value: authRepository),
          Provider(create: (c) => AnimeRepository(c.read<HttpClient>())),
          Provider(create: (c) => EpisodeRepository(c.read<HttpClient>())),
          Provider(create: (c) => TrackedShowRepository(c.read<HttpClient>())),
        ],
        child: MaterialApp.router(
          localizationsDelegates: const [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          routerConfig: router,
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));
    return (router: router, auth: auth);
  }

  testWidgets('push on a detail screen updates the URL', (tester) async {
    final app = await pumpApp(tester);

    app.router.push('/episodes/abc123');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.byType(EpisodeDetailView), findsOneWidget);
    expect(
      app.router.routeInformationProvider.value.uri.path,
      '/episodes/abc123',
    );
  });

  testWidgets('pop returns to the list URL', (tester) async {
    final app = await pumpApp(tester);

    app.router.push('/episodes/abc123');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    app.router.pop();
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(app.router.routeInformationProvider.value.uri.path, '/animes');
  });

  testWidgets(
    'unauthenticated user is redirected to login and restored after sign-in',
    (tester) async {
      final app = await pumpApp(tester, authenticated: false);

      app.router.go('/episodes/abc123');
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));

      expect(find.byType(LoginView), findsOneWidget);
      expect(app.router.state.matchedLocation, Routes.login);
      expect(app.router.state.uri.queryParameters['from'], '/episodes/abc123');

      await app.auth.login(username: 'admin', password: 'secret');
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));

      expect(find.byType(EpisodeDetailView), findsOneWidget);
      expect(
        app.router.routeInformationProvider.value.uri.path,
        '/episodes/abc123',
      );
    },
  );

  testWidgets('logout redirects back to login screen', (tester) async {
    final app = await pumpApp(tester);

    await app.auth.logout();
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 200));

    expect(find.byType(LoginView), findsOneWidget);
    expect(app.router.state.matchedLocation, Routes.login);
  });

  testWidgets('navigating to tracked shows renders the screen', (tester) async {
    final app = await pumpApp(tester);

    app.router.go(Routes.trackedShows);
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 200));

    expect(find.byType(TrackedShowsView), findsOneWidget);
    expect(app.router.state.matchedLocation, Routes.trackedShows);
  });
}
