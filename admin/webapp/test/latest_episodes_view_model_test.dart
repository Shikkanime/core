import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/viewmodels/latest_episodes_view_model.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';

Map<String, dynamic> _episodeJson({
  required String id,
  required int number,
  String animeId = 'anime-1',
  String animeTitle = 'Frieren',
  String releaseDateTime = '2026-01-04T18:00:00',
}) => {
  'id': id,
  'animeId': animeId,
  'animeTitle': animeTitle,
  'season': 1,
  'episodeType': 'EPISODE',
  'number': number,
  'releaseDateTime': releaseDateTime,
  'title': 'Episode $number',
  'releaseCount': 1,
  'localizationCount': 1,
};

Map<String, dynamic> _pageJson({
  required int page,
  required List<Map<String, dynamic>> items,
  int totalPages = 2,
  int totalElements = 4,
}) => {
  'data': items,
  'page': page,
  'size': 2,
  'totalPages': totalPages,
  'totalElements': totalElements,
};

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  Future<LatestEpisodesViewModel> buildViewModel(
    MockClientHandler handler,
  ) async {
    final settings = SettingsViewModel();
    await settings.load();
    final httpClient = HttpClient(
      settings,
      client: MockClient(handler),
      baseUrl: 'http://localhost:8081',
    );
    return LatestEpisodesViewModel(EpisodeRepository(httpClient));
  }

  group('LatestEpisodesViewModel selection', () {
    test(
      'preserves selection across pages and sorts selectedEpisodes',
      () async {
        final viewModel = await buildViewModel((request) async {
          final page = int.parse(request.url.queryParameters['page'] ?? '1');
          final items = page == 1
              ? [
                  _episodeJson(id: 'ep-4', number: 4),
                  _episodeJson(id: 'ep-3', number: 3),
                ]
              : [
                  _episodeJson(id: 'ep-2', number: 2),
                  _episodeJson(id: 'ep-1', number: 1),
                ];
          return http.Response(
            jsonEncode(_pageJson(page: page, items: items)),
            200,
          );
        });

        await viewModel.load(page: 1);
        viewModel.toggleSelection(viewModel.episodes.first); // ep-4

        expect(viewModel.selectedCount, 1);
        expect(viewModel.hasSelection, isTrue);
        expect(viewModel.isSelected('ep-4'), isTrue);
        expect(viewModel.isCurrentPageAllSelected, isFalse);
        expect(viewModel.isCurrentPagePartiallySelected, isTrue);

        await viewModel.load(page: 2);
        expect(viewModel.selectedCount, 1);
        expect(viewModel.isCurrentPageAllSelected, isFalse);
        expect(viewModel.isCurrentPagePartiallySelected, isFalse);

        viewModel.toggleSelection(viewModel.episodes.last); // ep-1
        expect(viewModel.selectedCount, 2);
        expect(viewModel.selectedEpisodes.map((e) => e.id).toList(), [
          'ep-1',
          'ep-4',
        ]);

        // Toggling again removes ep-1 while keeping ep-4.
        viewModel.toggleSelection(viewModel.episodes.last);
        expect(viewModel.selectedCount, 1);
        expect(viewModel.isSelected('ep-1'), isFalse);
        expect(viewModel.isSelected('ep-4'), isTrue);
      },
    );

    test('refreshes selected episode models when their page reloads', () async {
      var loadCount = 0;
      final viewModel = await buildViewModel((request) async {
        loadCount++;
        final release = loadCount == 1
            ? '2026-01-04T18:00:00'
            : '2026-01-11T19:00:00';
        return http.Response(
          jsonEncode(
            _pageJson(
              page: 1,
              totalPages: 1,
              totalElements: 1,
              items: [
                _episodeJson(id: 'ep-1', number: 1, releaseDateTime: release),
              ],
            ),
          ),
          200,
        );
      });

      await viewModel.load(page: 1);
      viewModel.toggleSelection(viewModel.episodes.single);
      expect(
        viewModel.selectedEpisodes.single.releaseDateTime,
        DateTime(2026, 1, 4, 18, 0),
      );

      await viewModel.load(page: 1);
      expect(
        viewModel.selectedEpisodes.single.releaseDateTime,
        DateTime(2026, 1, 11, 19, 0),
      );
    });

    test('toggleSelectCurrentPage cycles none -> all -> none and partial -> all without dropping other pages', () async {
      final viewModel = await buildViewModel((request) async {
        final page = int.parse(request.url.queryParameters['page'] ?? '1');
        final items = page == 1
            ? [
                _episodeJson(id: 'ep-1', number: 1),
                _episodeJson(id: 'ep-2', number: 2),
              ]
            : [
                _episodeJson(id: 'ep-3', number: 3),
                _episodeJson(id: 'ep-4', number: 4),
              ];
        return http.Response(
          jsonEncode(_pageJson(page: page, items: items)),
          200,
        );
      });

      await viewModel.load(page: 1);
      expect(viewModel.isCurrentPageAllSelected, isFalse);
      expect(viewModel.isCurrentPagePartiallySelected, isFalse);

      // none -> all
      viewModel.toggleSelectCurrentPage();
      expect(viewModel.isCurrentPageAllSelected, isTrue);
      expect(viewModel.isCurrentPagePartiallySelected, isFalse);
      expect(viewModel.selectedCount, 2);

      // all -> none
      viewModel.toggleSelectCurrentPage();
      expect(viewModel.isCurrentPageAllSelected, isFalse);
      expect(viewModel.selectedCount, 0);

      // partial -> all
      viewModel.toggleSelection(viewModel.episodes.first);
      expect(viewModel.isCurrentPagePartiallySelected, isTrue);
      viewModel.toggleSelectCurrentPage();
      expect(viewModel.isCurrentPageAllSelected, isTrue);
      expect(viewModel.selectedCount, 2);

      // Select page 2 too, then deselect page 2: page 1 stays selected.
      await viewModel.load(page: 2);
      viewModel.toggleSelectCurrentPage();
      expect(viewModel.selectedCount, 4);
      viewModel.toggleSelectCurrentPage();
      expect(viewModel.selectedCount, 2);
      expect(viewModel.isSelected('ep-1'), isTrue);
      expect(viewModel.isSelected('ep-2'), isTrue);

      // clearSelection drops everything across all pages.
      viewModel.clearSelection();
      expect(viewModel.hasSelection, isFalse);
      expect(viewModel.selectedCount, 0);
    });
  });

  group('LatestEpisodesViewModel bulk update', () {
    test('sends expected PATCH payload, clears selection, and reloads current page on success', () async {
      Map<String, dynamic>? capturedBody;
      final requestedPages = <int>[];

      final viewModel = await buildViewModel((request) async {
        if (request.method == 'PATCH' &&
            request.url.path == '/v1/episodes/release-dates') {
          capturedBody = jsonDecode(request.body) as Map<String, dynamic>;
          return http.Response(jsonEncode({'updatedCount': 2}), 200);
        }

        final page = int.parse(request.url.queryParameters['page'] ?? '1');
        requestedPages.add(page);
        return http.Response(
          jsonEncode(
            _pageJson(
              page: page,
              items: [
                _episodeJson(id: 'ep-1', number: 1),
                _episodeJson(id: 'ep-2', number: 2),
              ],
            ),
          ),
          200,
        );
      });

      await viewModel.load(page: 2);
      viewModel.toggleSelectCurrentPage();
      expect(viewModel.selectedCount, 2);

      final error = await viewModel.updateSelectedReleaseDates({
        'ep-1': DateTime(2026, 2, 1, 18, 0),
        'ep-2': DateTime(2026, 2, 8, 18, 0),
      });

      expect(error, isNull);
      expect(viewModel.isUpdatingReleaseDates, isFalse);
      expect(viewModel.hasSelection, isFalse);
      expect(requestedPages, [2, 2]);
      expect(capturedBody, {
        'updates': [
          {
            'episodeId': 'ep-1',
            'releaseDateTime': DateTime(2026, 2, 1, 18, 0).toIso8601String(),
          },
          {
            'episodeId': 'ep-2',
            'releaseDateTime': DateTime(2026, 2, 8, 18, 0).toIso8601String(),
          },
        ],
      });
    });

    test(
      'keeps selection intact and returns error message on failure',
      () async {
        final viewModel = await buildViewModel((request) async {
          if (request.method == 'PATCH') {
            return http.Response(
              '',
              500,
              reasonPhrase: 'Internal Server Error',
            );
          }
          return http.Response(
            jsonEncode(
              _pageJson(page: 1, items: [_episodeJson(id: 'ep-1', number: 1)]),
            ),
            200,
          );
        });

        await viewModel.load(page: 1);
        viewModel.toggleSelection(viewModel.episodes.single);

        final error = await viewModel.updateSelectedReleaseDates({
          'ep-1': DateTime(2026, 2, 1, 18, 0),
        });

        expect(error, 'Internal Server Error');
        expect(viewModel.isUpdatingReleaseDates, isFalse);
        expect(viewModel.selectedCount, 1);
        expect(viewModel.isSelected('ep-1'), isTrue);
      },
    );
  });
}
