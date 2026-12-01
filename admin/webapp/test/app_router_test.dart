import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/repositories/anime_repository.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';
import 'package:shikkanime_admin/views/episode_detail/episode_detail_view.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  /// Pumps the real router over a mocked API: the list endpoints answer an empty page and
  /// the episode detail answers one stored episode.
  Future<GoRouter> pumpApp(WidgetTester tester) async {
    SharedPreferences.setMockInitialValues({});
    final settings = SettingsViewModel();
    await settings.load();
    final httpClient = HttpClient(
      settings,
      client: MockClient((request) async {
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
    final router = createRouter();

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: settings),
          Provider.value(value: httpClient),
          Provider(create: (c) => AnimeRepository(c.read<HttpClient>())),
          Provider(create: (c) => EpisodeRepository(c.read<HttpClient>())),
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
    return router;
  }

  testWidgets('push on a detail screen updates the URL', (tester) async {
    final router = await pumpApp(tester);

    router.push('/episodes/abc123');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.byType(EpisodeDetailView), findsOneWidget);
    expect(router.routeInformationProvider.value.uri.path, '/episodes/abc123');
  });

  testWidgets('pop returns to the list URL', (tester) async {
    final router = await pumpApp(tester);

    router.push('/episodes/abc123');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    router.pop();
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(router.routeInformationProvider.value.uri.path, '/animes');
  });
}
