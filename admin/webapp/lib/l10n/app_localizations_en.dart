// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get appTitle => 'Shikkanime — Administration';

  @override
  String get searchAnime => 'Search a title or an identifier...';

  @override
  String get refresh => 'Refresh';

  @override
  String get retry => 'Retry';

  @override
  String get loading => 'Loading...';

  @override
  String get loadError => 'Unable to load the data';

  @override
  String get noAnime => 'No anime stored';

  @override
  String get noResult => 'No anime matches this search';

  @override
  String get noEpisode => 'No episode stored for this anime';

  @override
  String get episodes => 'Episodes';

  @override
  String get platforms => 'Platforms';

  @override
  String get localizations => 'Translations';

  @override
  String get details => 'Details';

  @override
  String get episodeDetails => 'Episode details';

  @override
  String get identifier => 'Identifier';

  @override
  String get animeIdentifier => 'Anime identifier';

  @override
  String get openAnime => 'Open the anime page';

  @override
  String get normalizedTitle => 'Normalized title';

  @override
  String get createdAt => 'Created';

  @override
  String get updatedAt => 'Updated';

  @override
  String get artwork => 'Artwork';

  @override
  String get noArtwork => 'No artwork';

  @override
  String get releaseDate => 'Release date';

  @override
  String get duration => 'Duration';

  @override
  String get season => 'Season';

  @override
  String get number => 'Number';

  @override
  String get episodeType => 'Type';

  @override
  String get audioLocale => 'Audio';

  @override
  String get uncensored => 'Uncensored';

  @override
  String get platformId => 'Platform identifier';

  @override
  String get url => 'URL';

  @override
  String get language => 'Language';

  @override
  String get title => 'Title';

  @override
  String get description => 'Description';

  @override
  String get noDescription => 'No description';

  @override
  String get page => 'Page';

  @override
  String ofTotal(int total) {
    return 'of $total';
  }

  @override
  String get goToPage => 'Go to page';

  @override
  String get firstPage => 'First page';

  @override
  String get previousPage => 'Previous page';

  @override
  String get nextPage => 'Next page';

  @override
  String get lastPage => 'Last page';

  @override
  String episodeIdentity(int season, String type, int number) {
    return 'Season $season • $type $number';
  }

  @override
  String durationMinutes(int minutes) {
    return '$minutes min';
  }

  @override
  String animeCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count animes',
      one: '1 anime',
      zero: 'No anime',
    );
    return '$_temp0';
  }

  @override
  String episodeCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count episodes',
      one: '1 episode',
      zero: 'No episode',
    );
    return '$_temp0';
  }

  @override
  String releaseCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count releases',
      one: '1 release',
      zero: 'No release',
    );
    return '$_temp0';
  }

  @override
  String localizationCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count translations',
      one: '1 translation',
      zero: 'No translation',
    );
    return '$_temp0';
  }

  @override
  String get settings => 'Settings';

  @override
  String get requestFormat => 'Request format';

  @override
  String get requestFormatDescription =>
      'The format used by every administration API request. JSON is the default; Protobuf and CBOR send less data over the network.';

  @override
  String get formatJson => 'JSON';

  @override
  String get formatProtobuf => 'Protobuf';

  @override
  String get formatCbor => 'CBOR';

  @override
  String get formatJsonDescription =>
      'Readable text. The default, and the easiest format to inspect.';

  @override
  String get formatProtobufDescription =>
      'Compact binary format. The smallest payload of the three.';

  @override
  String get formatCborDescription =>
      'Compact binary format. Smaller than JSON and self-describing.';

  @override
  String get formatAppliedOnNextRequest =>
      'The format applies to the next request. Refresh the list to reload the current data with it.';

  @override
  String get appShortTitle => 'Shikkanime';

  @override
  String get navigationAnimes => 'Animes';

  @override
  String get navigationEpisodes => 'Episodes';

  @override
  String get noEpisodeStored => 'No episode stored';

  @override
  String episodeTypeName(String value) {
    String _temp0 = intl.Intl.selectLogic(value, {
      'EPISODE': 'Episode',
      'FILM': 'Film',
      'SPECIAL': 'Special',
      'SUMMARY': 'Recap',
      'SPIN_OFF': 'Spin-off',
      'other': '$value',
    });
    return '$_temp0';
  }

  @override
  String platformName(String value) {
    String _temp0 = intl.Intl.selectLogic(value, {
      'ANIMATION_DIGITAL_NETWORK': 'ADN',
      'CRUNCHYROLL': 'Crunchyroll',
      'DISNEY_PLUS': 'Disney+',
      'NETFLIX': 'Netflix',
      'PRIME_VIDEO': 'Prime Video',
      'other': '$value',
    });
    return '$_temp0';
  }

  @override
  String imageTypeName(String value) {
    String _temp0 = intl.Intl.selectLogic(value, {
      'BANNER': 'Banner',
      'CAROUSEL': 'Carousel',
      'THUMBNAIL': 'Thumbnail',
      'TITLE': 'Title',
      'other': '$value',
    });
    return '$_temp0';
  }

  @override
  String get metadataLinks => 'Metadata links';

  @override
  String metadataPlatformName(String value) {
    String _temp0 = intl.Intl.selectLogic(value, {
      'ANILIST': 'AniList',
      'MYANIMELIST': 'MyAnimeList',
      'ANIDB': 'AniDB',
      'other': '$value',
    });
    return '$_temp0';
  }

  @override
  String get save => 'Save';

  @override
  String get cancel => 'Cancel';

  @override
  String get manualArtwork => 'Manual';

  @override
  String get releaseArtworkOverride => 'Release override';

  @override
  String get artworkUpdated => 'Artwork updated';

  @override
  String get artworkReleased => 'Artwork released to platform harvests';

  @override
  String get manualReleaseDate => 'Manual';

  @override
  String get releaseDateOutOfSync => 'The date matches no platform release';

  @override
  String get releaseDateOverride => 'Release override';

  @override
  String get releaseDateUpdated => 'Release date updated';

  @override
  String get releaseDateReleased =>
      'Release date released to platform harvests';

  @override
  String selectedEpisodeCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count episodes selected',
      one: '1 episode selected',
      zero: 'No episode selected',
    );
    return '$_temp0';
  }

  @override
  String get selectAllOnPage => 'Select all on this page';

  @override
  String get clearSelection => 'Clear selection';

  @override
  String get editReleaseDates => 'Edit release dates';

  @override
  String get bulkReleaseDatesTitle => 'Update release dates';

  @override
  String get baseReleaseDate => 'Start release date';

  @override
  String get selectDateTime => 'Select date and time';

  @override
  String get incrementalDates => 'Incremental (weekly)';

  @override
  String get incrementalDatesDescription =>
      'Adds one week per episode and accounts for gaps in episode numbers.';

  @override
  String get releaseDatePreview => 'Scheduled dates';

  @override
  String get resetAdjustments => 'Reset adjustments';

  @override
  String weekGapBadge(int weeks) {
    return '+${weeks}w';
  }

  @override
  String get manualAdjustment => 'Adjusted manually';

  @override
  String get ageRating => 'Age rating';

  @override
  String get genres => 'Genres';

  @override
  String ageRatingName(String value) {
    String _temp0 = intl.Intl.selectLogic(value, {
      'ALL': 'All ages',
      'AGE_10': '10+',
      'AGE_12': '12+',
      'AGE_16': '16+',
      'AGE_18': '18+',
      'other': '$value',
    });
    return '$_temp0';
  }

  @override
  String genreName(String value) {
    String _temp0 = intl.Intl.selectLogic(value, {
      'ACTION': 'Action',
      'ADVENTURE': 'Adventure',
      'COMEDY': 'Comedy',
      'DRAMA': 'Drama',
      'ECCHI': 'Ecchi',
      'FANTASY': 'Fantasy',
      'HAREM': 'Harem',
      'HISTORICAL': 'Historical',
      'HORROR': 'Horror',
      'ISEKAI': 'Isekai',
      'JOSEI': 'Josei',
      'KIDS': 'Kids',
      'MARTIAL_ARTS': 'Martial arts',
      'MECHA': 'Mecha',
      'MILITARY': 'Military',
      'MUSIC': 'Music',
      'MYSTERY': 'Mystery',
      'PSYCHOLOGICAL': 'Psychological',
      'ROMANCE': 'Romance',
      'SCHOOL': 'School',
      'SCI_FI': 'Sci-Fi',
      'SEINEN': 'Seinen',
      'SHOJO': 'Shojo',
      'SHONEN': 'Shonen',
      'SLICE_OF_LIFE': 'Slice of life',
      'SPORTS': 'Sports',
      'SUPERNATURAL': 'Supernatural',
      'THRILLER': 'Thriller',
      'other': '$value',
    });
    return '$_temp0';
  }

  @override
  String releaseDatesUpdated(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Release dates updated for $count episodes',
      one: 'Release date updated for 1 episode',
    );
    return '$_temp0';
  }

  @override
  String get loginTitle => 'Sign in';

  @override
  String get loginSubtitle =>
      'Sign in with your administrator account to manage the catalog.';

  @override
  String get username => 'Username';

  @override
  String get password => 'Password';

  @override
  String get usernameRequired => 'Username is required';

  @override
  String get passwordRequired => 'Password is required';

  @override
  String get signIn => 'Sign in';

  @override
  String get signOut => 'Sign out';

  @override
  String get showPassword => 'Show password';

  @override
  String get hidePassword => 'Hide password';

  @override
  String get invalidCredentials => 'Invalid username or password';

  @override
  String get sessionExpired =>
      'Your session has expired. Please sign in again.';

  @override
  String get loginFailed => 'Unable to sign in. Please try again.';

  @override
  String signedInAs(String username) {
    return 'Signed in as $username';
  }

  @override
  String get navigationTrackedShows => 'Tracked shows';

  @override
  String get trackedShowsTitle => 'Prime Video tracked shows';

  @override
  String get searchTrackedShows => 'Search an identifier or label...';

  @override
  String get addTrackedShow => 'Add show';

  @override
  String get addTrackedShowTitle => 'Add Prime Video show';

  @override
  String get primeVideoIdOrUrl => 'Prime Video ID or URL';

  @override
  String get primeVideoIdOrUrlHint =>
      'https://www.primevideo.com/-/fr/detail/0FHCA8284...';

  @override
  String get primeVideoIdRequired =>
      'Enter a Prime Video identifier or detail URL';

  @override
  String get optionalLabel => 'Label (optional)';

  @override
  String get enabled => 'Enabled';

  @override
  String get disabled => 'Disabled';

  @override
  String get lastDetected => 'Last detected';

  @override
  String get neverDetected => 'Never';

  @override
  String get noTrackedShows => 'No tracked show configured';

  @override
  String get noTrackedShowResult => 'No tracked show matches this search';

  @override
  String get editLabel => 'Edit label';

  @override
  String get editLabelTitle => 'Edit tracked show label';

  @override
  String get deleteTrackedShow => 'Delete';

  @override
  String get deleteTrackedShowTitle => 'Remove tracked show';

  @override
  String deleteTrackedShowConfirm(String name) {
    return 'Remove $name from the tracking list? Already harvested animes stay in the catalog.';
  }

  @override
  String trackedShowCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count tracked shows',
      one: '1 tracked show',
      zero: 'No tracked show',
    );
    return '$_temp0';
  }

  @override
  String get trackedShowAdded => 'Tracked show added';

  @override
  String get trackedShowUpdated => 'Tracked show updated';

  @override
  String get trackedShowDeleted => 'Tracked show removed';

  @override
  String get trackedShowDuplicate => 'This show is already tracked';

  @override
  String get trackedShowInvalid => 'Invalid Prime Video identifier or URL';

  @override
  String get trackedShowActionFailed => 'Unable to update tracked show';
}
