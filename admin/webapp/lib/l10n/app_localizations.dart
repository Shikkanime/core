import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_en.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'l10n/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations? of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations);
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[Locale('en')];

  /// No description provided for @appTitle.
  ///
  /// In en, this message translates to:
  /// **'Shikkanime — Administration'**
  String get appTitle;

  /// No description provided for @searchAnime.
  ///
  /// In en, this message translates to:
  /// **'Search a title or an identifier...'**
  String get searchAnime;

  /// No description provided for @refresh.
  ///
  /// In en, this message translates to:
  /// **'Refresh'**
  String get refresh;

  /// No description provided for @retry.
  ///
  /// In en, this message translates to:
  /// **'Retry'**
  String get retry;

  /// No description provided for @loading.
  ///
  /// In en, this message translates to:
  /// **'Loading...'**
  String get loading;

  /// No description provided for @loadError.
  ///
  /// In en, this message translates to:
  /// **'Unable to load the data'**
  String get loadError;

  /// No description provided for @noAnime.
  ///
  /// In en, this message translates to:
  /// **'No anime stored'**
  String get noAnime;

  /// No description provided for @noResult.
  ///
  /// In en, this message translates to:
  /// **'No anime matches this search'**
  String get noResult;

  /// No description provided for @noEpisode.
  ///
  /// In en, this message translates to:
  /// **'No episode stored for this anime'**
  String get noEpisode;

  /// No description provided for @episodes.
  ///
  /// In en, this message translates to:
  /// **'Episodes'**
  String get episodes;

  /// No description provided for @platforms.
  ///
  /// In en, this message translates to:
  /// **'Platforms'**
  String get platforms;

  /// No description provided for @localizations.
  ///
  /// In en, this message translates to:
  /// **'Translations'**
  String get localizations;

  /// No description provided for @details.
  ///
  /// In en, this message translates to:
  /// **'Details'**
  String get details;

  /// No description provided for @episodeDetails.
  ///
  /// In en, this message translates to:
  /// **'Episode details'**
  String get episodeDetails;

  /// No description provided for @identifier.
  ///
  /// In en, this message translates to:
  /// **'Identifier'**
  String get identifier;

  /// No description provided for @animeIdentifier.
  ///
  /// In en, this message translates to:
  /// **'Anime identifier'**
  String get animeIdentifier;

  /// No description provided for @openAnime.
  ///
  /// In en, this message translates to:
  /// **'Open the anime page'**
  String get openAnime;

  /// No description provided for @normalizedTitle.
  ///
  /// In en, this message translates to:
  /// **'Normalized title'**
  String get normalizedTitle;

  /// No description provided for @createdAt.
  ///
  /// In en, this message translates to:
  /// **'Created'**
  String get createdAt;

  /// No description provided for @updatedAt.
  ///
  /// In en, this message translates to:
  /// **'Updated'**
  String get updatedAt;

  /// No description provided for @artwork.
  ///
  /// In en, this message translates to:
  /// **'Artwork'**
  String get artwork;

  /// No description provided for @noArtwork.
  ///
  /// In en, this message translates to:
  /// **'No artwork'**
  String get noArtwork;

  /// No description provided for @releaseDate.
  ///
  /// In en, this message translates to:
  /// **'Release date'**
  String get releaseDate;

  /// No description provided for @duration.
  ///
  /// In en, this message translates to:
  /// **'Duration'**
  String get duration;

  /// No description provided for @season.
  ///
  /// In en, this message translates to:
  /// **'Season'**
  String get season;

  /// No description provided for @number.
  ///
  /// In en, this message translates to:
  /// **'Number'**
  String get number;

  /// No description provided for @episodeType.
  ///
  /// In en, this message translates to:
  /// **'Type'**
  String get episodeType;

  /// No description provided for @audioLocale.
  ///
  /// In en, this message translates to:
  /// **'Audio'**
  String get audioLocale;

  /// No description provided for @uncensored.
  ///
  /// In en, this message translates to:
  /// **'Uncensored'**
  String get uncensored;

  /// No description provided for @platformId.
  ///
  /// In en, this message translates to:
  /// **'Platform identifier'**
  String get platformId;

  /// No description provided for @url.
  ///
  /// In en, this message translates to:
  /// **'URL'**
  String get url;

  /// No description provided for @language.
  ///
  /// In en, this message translates to:
  /// **'Language'**
  String get language;

  /// No description provided for @title.
  ///
  /// In en, this message translates to:
  /// **'Title'**
  String get title;

  /// No description provided for @description.
  ///
  /// In en, this message translates to:
  /// **'Description'**
  String get description;

  /// No description provided for @noDescription.
  ///
  /// In en, this message translates to:
  /// **'No description'**
  String get noDescription;

  /// No description provided for @page.
  ///
  /// In en, this message translates to:
  /// **'Page'**
  String get page;

  /// No description provided for @ofTotal.
  ///
  /// In en, this message translates to:
  /// **'of {total}'**
  String ofTotal(int total);

  /// No description provided for @goToPage.
  ///
  /// In en, this message translates to:
  /// **'Go to page'**
  String get goToPage;

  /// No description provided for @firstPage.
  ///
  /// In en, this message translates to:
  /// **'First page'**
  String get firstPage;

  /// No description provided for @previousPage.
  ///
  /// In en, this message translates to:
  /// **'Previous page'**
  String get previousPage;

  /// No description provided for @nextPage.
  ///
  /// In en, this message translates to:
  /// **'Next page'**
  String get nextPage;

  /// No description provided for @lastPage.
  ///
  /// In en, this message translates to:
  /// **'Last page'**
  String get lastPage;

  /// No description provided for @episodeIdentity.
  ///
  /// In en, this message translates to:
  /// **'Season {season} • {type} {number}'**
  String episodeIdentity(int season, String type, int number);

  /// No description provided for @durationMinutes.
  ///
  /// In en, this message translates to:
  /// **'{minutes} min'**
  String durationMinutes(int minutes);

  /// No description provided for @animeCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{No anime} =1{1 anime} other{{count} animes}}'**
  String animeCount(int count);

  /// No description provided for @episodeCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{No episode} =1{1 episode} other{{count} episodes}}'**
  String episodeCount(int count);

  /// No description provided for @releaseCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{No release} =1{1 release} other{{count} releases}}'**
  String releaseCount(int count);

  /// No description provided for @localizationCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{No translation} =1{1 translation} other{{count} translations}}'**
  String localizationCount(int count);

  /// No description provided for @settings.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get settings;

  /// No description provided for @requestFormat.
  ///
  /// In en, this message translates to:
  /// **'Request format'**
  String get requestFormat;

  /// No description provided for @requestFormatDescription.
  ///
  /// In en, this message translates to:
  /// **'The format used by every administration API request. JSON is the default; Protobuf and CBOR send less data over the network.'**
  String get requestFormatDescription;

  /// No description provided for @formatJson.
  ///
  /// In en, this message translates to:
  /// **'JSON'**
  String get formatJson;

  /// No description provided for @formatProtobuf.
  ///
  /// In en, this message translates to:
  /// **'Protobuf'**
  String get formatProtobuf;

  /// No description provided for @formatCbor.
  ///
  /// In en, this message translates to:
  /// **'CBOR'**
  String get formatCbor;

  /// No description provided for @formatJsonDescription.
  ///
  /// In en, this message translates to:
  /// **'Readable text. The default, and the easiest format to inspect.'**
  String get formatJsonDescription;

  /// No description provided for @formatProtobufDescription.
  ///
  /// In en, this message translates to:
  /// **'Compact binary format. The smallest payload of the three.'**
  String get formatProtobufDescription;

  /// No description provided for @formatCborDescription.
  ///
  /// In en, this message translates to:
  /// **'Compact binary format. Smaller than JSON and self-describing.'**
  String get formatCborDescription;

  /// No description provided for @formatAppliedOnNextRequest.
  ///
  /// In en, this message translates to:
  /// **'The format applies to the next request. Refresh the list to reload the current data with it.'**
  String get formatAppliedOnNextRequest;

  /// No description provided for @appShortTitle.
  ///
  /// In en, this message translates to:
  /// **'Shikkanime'**
  String get appShortTitle;

  /// No description provided for @navigationAnimes.
  ///
  /// In en, this message translates to:
  /// **'Animes'**
  String get navigationAnimes;

  /// No description provided for @navigationEpisodes.
  ///
  /// In en, this message translates to:
  /// **'Episodes'**
  String get navigationEpisodes;

  /// No description provided for @noEpisodeStored.
  ///
  /// In en, this message translates to:
  /// **'No episode stored'**
  String get noEpisodeStored;

  /// No description provided for @episodeTypeName.
  ///
  /// In en, this message translates to:
  /// **'{value, select, EPISODE{Episode} FILM{Film} SPECIAL{Special} SUMMARY{Recap} SPIN_OFF{Spin-off} other{{value}}}'**
  String episodeTypeName(String value);

  /// No description provided for @platformName.
  ///
  /// In en, this message translates to:
  /// **'{value, select, ANIMATION_DIGITAL_NETWORK{ADN} CRUNCHYROLL{Crunchyroll} DISNEY_PLUS{Disney+} NETFLIX{Netflix} PRIME_VIDEO{Prime Video} other{{value}}}'**
  String platformName(String value);

  /// No description provided for @imageTypeName.
  ///
  /// In en, this message translates to:
  /// **'{value, select, BANNER{Banner} CAROUSEL{Carousel} THUMBNAIL{Thumbnail} TITLE{Title} other{{value}}}'**
  String imageTypeName(String value);

  /// No description provided for @metadataLinks.
  ///
  /// In en, this message translates to:
  /// **'Metadata links'**
  String get metadataLinks;

  /// No description provided for @metadataPlatformName.
  ///
  /// In en, this message translates to:
  /// **'{value, select, ANILIST{AniList} MYANIMELIST{MyAnimeList} ANIDB{AniDB} other{{value}}}'**
  String metadataPlatformName(String value);

  /// No description provided for @save.
  ///
  /// In en, this message translates to:
  /// **'Save'**
  String get save;

  /// No description provided for @cancel.
  ///
  /// In en, this message translates to:
  /// **'Cancel'**
  String get cancel;

  /// No description provided for @manualArtwork.
  ///
  /// In en, this message translates to:
  /// **'Manual'**
  String get manualArtwork;

  /// No description provided for @releaseArtworkOverride.
  ///
  /// In en, this message translates to:
  /// **'Release override'**
  String get releaseArtworkOverride;

  /// No description provided for @artworkUpdated.
  ///
  /// In en, this message translates to:
  /// **'Artwork updated'**
  String get artworkUpdated;

  /// No description provided for @artworkReleased.
  ///
  /// In en, this message translates to:
  /// **'Artwork released to platform harvests'**
  String get artworkReleased;

  /// No description provided for @manualReleaseDate.
  ///
  /// In en, this message translates to:
  /// **'Manual'**
  String get manualReleaseDate;

  /// No description provided for @releaseDateOutOfSync.
  ///
  /// In en, this message translates to:
  /// **'The date matches no platform release'**
  String get releaseDateOutOfSync;

  /// No description provided for @releaseDateOverride.
  ///
  /// In en, this message translates to:
  /// **'Release override'**
  String get releaseDateOverride;

  /// No description provided for @releaseDateUpdated.
  ///
  /// In en, this message translates to:
  /// **'Release date updated'**
  String get releaseDateUpdated;

  /// No description provided for @releaseDateReleased.
  ///
  /// In en, this message translates to:
  /// **'Release date released to platform harvests'**
  String get releaseDateReleased;

  /// No description provided for @selectedEpisodeCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{No episode selected} =1{1 episode selected} other{{count} episodes selected}}'**
  String selectedEpisodeCount(int count);

  /// No description provided for @selectAllOnPage.
  ///
  /// In en, this message translates to:
  /// **'Select all on this page'**
  String get selectAllOnPage;

  /// No description provided for @clearSelection.
  ///
  /// In en, this message translates to:
  /// **'Clear selection'**
  String get clearSelection;

  /// No description provided for @editReleaseDates.
  ///
  /// In en, this message translates to:
  /// **'Edit release dates'**
  String get editReleaseDates;

  /// No description provided for @bulkReleaseDatesTitle.
  ///
  /// In en, this message translates to:
  /// **'Update release dates'**
  String get bulkReleaseDatesTitle;

  /// No description provided for @baseReleaseDate.
  ///
  /// In en, this message translates to:
  /// **'Start release date'**
  String get baseReleaseDate;

  /// No description provided for @selectDateTime.
  ///
  /// In en, this message translates to:
  /// **'Select date and time'**
  String get selectDateTime;

  /// No description provided for @incrementalDates.
  ///
  /// In en, this message translates to:
  /// **'Incremental (weekly)'**
  String get incrementalDates;

  /// No description provided for @incrementalDatesDescription.
  ///
  /// In en, this message translates to:
  /// **'Adds one week per episode and accounts for gaps in episode numbers.'**
  String get incrementalDatesDescription;

  /// No description provided for @releaseDatePreview.
  ///
  /// In en, this message translates to:
  /// **'Scheduled dates'**
  String get releaseDatePreview;

  /// No description provided for @resetAdjustments.
  ///
  /// In en, this message translates to:
  /// **'Reset adjustments'**
  String get resetAdjustments;

  /// No description provided for @weekGapBadge.
  ///
  /// In en, this message translates to:
  /// **'+{weeks}w'**
  String weekGapBadge(int weeks);

  /// No description provided for @manualAdjustment.
  ///
  /// In en, this message translates to:
  /// **'Adjusted manually'**
  String get manualAdjustment;

  /// No description provided for @ageRating.
  ///
  /// In en, this message translates to:
  /// **'Age rating'**
  String get ageRating;

  /// No description provided for @genres.
  ///
  /// In en, this message translates to:
  /// **'Genres'**
  String get genres;

  /// No description provided for @ageRatingName.
  ///
  /// In en, this message translates to:
  /// **'{value, select, ALL{All ages} AGE_10{10+} AGE_12{12+} AGE_16{16+} AGE_18{18+} other{{value}}}'**
  String ageRatingName(String value);

  /// No description provided for @genreName.
  ///
  /// In en, this message translates to:
  /// **'{value, select, ACTION{Action} ADVENTURE{Adventure} COMEDY{Comedy} DRAMA{Drama} ECCHI{Ecchi} FANTASY{Fantasy} HAREM{Harem} HISTORICAL{Historical} HORROR{Horror} ISEKAI{Isekai} JOSEI{Josei} KIDS{Kids} MARTIAL_ARTS{Martial arts} MECHA{Mecha} MILITARY{Military} MUSIC{Music} MYSTERY{Mystery} PSYCHOLOGICAL{Psychological} ROMANCE{Romance} SCHOOL{School} SCI_FI{Sci-Fi} SEINEN{Seinen} SHOJO{Shojo} SHONEN{Shonen} SLICE_OF_LIFE{Slice of life} SPORTS{Sports} SUPERNATURAL{Supernatural} THRILLER{Thriller} other{{value}}}'**
  String genreName(String value);

  /// No description provided for @releaseDatesUpdated.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =1{Release date updated for 1 episode} other{Release dates updated for {count} episodes}}'**
  String releaseDatesUpdated(int count);

  /// No description provided for @loginTitle.
  ///
  /// In en, this message translates to:
  /// **'Sign in'**
  String get loginTitle;

  /// No description provided for @loginSubtitle.
  ///
  /// In en, this message translates to:
  /// **'Sign in with your administrator account to manage the catalog.'**
  String get loginSubtitle;

  /// No description provided for @username.
  ///
  /// In en, this message translates to:
  /// **'Username'**
  String get username;

  /// No description provided for @password.
  ///
  /// In en, this message translates to:
  /// **'Password'**
  String get password;

  /// No description provided for @usernameRequired.
  ///
  /// In en, this message translates to:
  /// **'Username is required'**
  String get usernameRequired;

  /// No description provided for @passwordRequired.
  ///
  /// In en, this message translates to:
  /// **'Password is required'**
  String get passwordRequired;

  /// No description provided for @signIn.
  ///
  /// In en, this message translates to:
  /// **'Sign in'**
  String get signIn;

  /// No description provided for @signOut.
  ///
  /// In en, this message translates to:
  /// **'Sign out'**
  String get signOut;

  /// No description provided for @showPassword.
  ///
  /// In en, this message translates to:
  /// **'Show password'**
  String get showPassword;

  /// No description provided for @hidePassword.
  ///
  /// In en, this message translates to:
  /// **'Hide password'**
  String get hidePassword;

  /// No description provided for @invalidCredentials.
  ///
  /// In en, this message translates to:
  /// **'Invalid username or password'**
  String get invalidCredentials;

  /// No description provided for @sessionExpired.
  ///
  /// In en, this message translates to:
  /// **'Your session has expired. Please sign in again.'**
  String get sessionExpired;

  /// No description provided for @loginFailed.
  ///
  /// In en, this message translates to:
  /// **'Unable to sign in. Please try again.'**
  String get loginFailed;

  /// No description provided for @signedInAs.
  ///
  /// In en, this message translates to:
  /// **'Signed in as {username}'**
  String signedInAs(String username);

  /// No description provided for @navigationTrackedShows.
  ///
  /// In en, this message translates to:
  /// **'Tracked shows'**
  String get navigationTrackedShows;

  /// No description provided for @trackedShowsTitle.
  ///
  /// In en, this message translates to:
  /// **'Prime Video tracked shows'**
  String get trackedShowsTitle;

  /// No description provided for @searchTrackedShows.
  ///
  /// In en, this message translates to:
  /// **'Search an identifier or label...'**
  String get searchTrackedShows;

  /// No description provided for @addTrackedShow.
  ///
  /// In en, this message translates to:
  /// **'Add show'**
  String get addTrackedShow;

  /// No description provided for @addTrackedShowTitle.
  ///
  /// In en, this message translates to:
  /// **'Add Prime Video show'**
  String get addTrackedShowTitle;

  /// No description provided for @primeVideoIdOrUrl.
  ///
  /// In en, this message translates to:
  /// **'Prime Video ID or URL'**
  String get primeVideoIdOrUrl;

  /// No description provided for @primeVideoIdOrUrlHint.
  ///
  /// In en, this message translates to:
  /// **'https://www.primevideo.com/-/fr/detail/0FHCA8284...'**
  String get primeVideoIdOrUrlHint;

  /// No description provided for @primeVideoIdRequired.
  ///
  /// In en, this message translates to:
  /// **'Enter a Prime Video identifier or detail URL'**
  String get primeVideoIdRequired;

  /// No description provided for @optionalLabel.
  ///
  /// In en, this message translates to:
  /// **'Label (optional)'**
  String get optionalLabel;

  /// No description provided for @enabled.
  ///
  /// In en, this message translates to:
  /// **'Enabled'**
  String get enabled;

  /// No description provided for @disabled.
  ///
  /// In en, this message translates to:
  /// **'Disabled'**
  String get disabled;

  /// No description provided for @lastDetected.
  ///
  /// In en, this message translates to:
  /// **'Last detected'**
  String get lastDetected;

  /// No description provided for @neverDetected.
  ///
  /// In en, this message translates to:
  /// **'Never'**
  String get neverDetected;

  /// No description provided for @noTrackedShows.
  ///
  /// In en, this message translates to:
  /// **'No tracked show configured'**
  String get noTrackedShows;

  /// No description provided for @noTrackedShowResult.
  ///
  /// In en, this message translates to:
  /// **'No tracked show matches this search'**
  String get noTrackedShowResult;

  /// No description provided for @editLabel.
  ///
  /// In en, this message translates to:
  /// **'Edit label'**
  String get editLabel;

  /// No description provided for @editLabelTitle.
  ///
  /// In en, this message translates to:
  /// **'Edit tracked show label'**
  String get editLabelTitle;

  /// No description provided for @deleteTrackedShow.
  ///
  /// In en, this message translates to:
  /// **'Delete'**
  String get deleteTrackedShow;

  /// No description provided for @deleteTrackedShowTitle.
  ///
  /// In en, this message translates to:
  /// **'Remove tracked show'**
  String get deleteTrackedShowTitle;

  /// No description provided for @deleteTrackedShowConfirm.
  ///
  /// In en, this message translates to:
  /// **'Remove {name} from the tracking list? Already harvested animes stay in the catalog.'**
  String deleteTrackedShowConfirm(String name);

  /// No description provided for @trackedShowCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{No tracked show} =1{1 tracked show} other{{count} tracked shows}}'**
  String trackedShowCount(int count);

  /// No description provided for @trackedShowAdded.
  ///
  /// In en, this message translates to:
  /// **'Tracked show added'**
  String get trackedShowAdded;

  /// No description provided for @trackedShowUpdated.
  ///
  /// In en, this message translates to:
  /// **'Tracked show updated'**
  String get trackedShowUpdated;

  /// No description provided for @trackedShowDeleted.
  ///
  /// In en, this message translates to:
  /// **'Tracked show removed'**
  String get trackedShowDeleted;

  /// No description provided for @trackedShowDuplicate.
  ///
  /// In en, this message translates to:
  /// **'This show is already tracked'**
  String get trackedShowDuplicate;

  /// No description provided for @trackedShowInvalid.
  ///
  /// In en, this message translates to:
  /// **'Invalid Prime Video identifier or URL'**
  String get trackedShowInvalid;

  /// No description provided for @trackedShowActionFailed.
  ///
  /// In en, this message translates to:
  /// **'Unable to update tracked show'**
  String get trackedShowActionFailed;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['en'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'en':
      return AppLocalizationsEn();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
