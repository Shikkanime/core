import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shikkanime_admin/core/widgets/artwork_preview.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/models/anime/anime_detail_model.dart';
import 'package:shikkanime_admin/models/enums/image_type.dart';
import 'package:shikkanime_admin/views/anime_detail/widgets/anime_header.dart';
import 'package:shikkanime_admin/views/anime_detail/widgets/image_artwork_row.dart';

void main() {
  testWidgets('platform data stays visible without platform search actions', (
    tester,
  ) async {
    final anime = AnimeDetailModel.fromJson({
      'id': 'anime-id',
      'normalizedTitle': 'One Piece',
      'localizations': <dynamic>[],
      'images': <dynamic>[],
      'platforms': [
        {'platform': 'CRUNCHYROLL', 'platformId': '123'},
      ],
    });

    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(
          body: SingleChildScrollView(
            child: AnimeHeader(
              anime: anime,
              isSavingImage: false,
              onUpdateImage: (_, _) async => null,
              onResetImage: (_) async => null,
            ),
          ),
        ),
      ),
    );

    expect(find.text('Crunchyroll #123'), findsOneWidget);
    expect(find.byType(ActionChip), findsNothing);
    expect(find.byType(Chip), findsOneWidget);
  });

  testWidgets('renders all artwork slots and submits missing carousel and title urls', (
    tester,
  ) async {
    final anime = AnimeDetailModel.fromJson({
      'id': 'anime-id',
      'normalizedTitle': 'One Piece',
      'localizations': <dynamic>[],
      'images': [
        {'type': 'BANNER', 'url': 'https://cdn.example.com/banner.jpg'},
      ],
      'platforms': <dynamic>[],
    });
    final submitted = <(ImageType, String)>[];

    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(
          body: SingleChildScrollView(
            child: AnimeHeader(
              anime: anime,
              isSavingImage: false,
              onUpdateImage: (image, url) async {
                submitted.add((image.type, url));
                return null;
              },
              onResetImage: (_) async => null,
            ),
          ),
        ),
      ),
    );

    final rows = tester
        .widgetList<ImageArtworkRow>(find.byType(ImageArtworkRow))
        .toList();
    expect(
      rows.map((row) => row.image.type),
      [
        ImageType.THUMBNAIL,
        ImageType.BANNER,
        ImageType.CAROUSEL,
        ImageType.TITLE,
      ],
    );
    expect(find.text('Carousel — '), findsOneWidget);
    expect(find.text('Title — '), findsOneWidget);
    expect(find.byType(ArtworkPreview), findsNWidgets(4));
    expect(find.textContaining('CORS'), findsNothing);

    await tester.enterText(
      find.byType(TextField).at(2),
      'https://cdn.example.com/carousel.jpg',
    );
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byType(TextField).at(3),
      'https://cdn.example.com/title.png',
    );
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();

    expect(submitted, [
      (ImageType.CAROUSEL, 'https://cdn.example.com/carousel.jpg'),
      (ImageType.TITLE, 'https://cdn.example.com/title.png'),
    ]);
  });

  testWidgets('renders age rating, studio, genre chips, and clickable platform links', (
    tester,
  ) async {
    final anime = AnimeDetailModel.fromJson({
      'id': 'anime-id',
      'normalizedTitle': 'Tougen Anki',
      'ageRating': 'AGE_16',
      'studio': 'Studio Hibari',
      'genres': ['ACTION', 'FANTASY'],
      'localizations': <dynamic>[],
      'images': <dynamic>[],
      'platforms': [
        {
          'platform': 'ANIMATION_DIGITAL_NETWORK',
          'platformId': '1311',
          'url': 'https://animationdigitalnetwork.com/video/1311-tougen-anki',
        },
      ],
    });

    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(
          body: SingleChildScrollView(
            child: AnimeHeader(
              anime: anime,
              isSavingImage: false,
              onUpdateImage: (_, _) async => null,
              onResetImage: (_) async => null,
            ),
          ),
        ),
      ),
    );

    expect(find.text('16+'), findsOneWidget);
    expect(find.text('Studio Hibari'), findsOneWidget);
    expect(find.text('Action'), findsOneWidget);
    expect(find.text('Fantasy'), findsOneWidget);
    expect(find.byType(ActionChip), findsOneWidget);
    expect(find.text('ADN #1311'), findsOneWidget);
  });
}
