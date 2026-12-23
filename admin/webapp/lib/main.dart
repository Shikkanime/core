import 'package:go_router/go_router.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:shikkanime_admin/core/network/http_client.dart';
import 'package:shikkanime_admin/core/theme/app_theme.dart';
import 'package:shikkanime_admin/l10n/app_localizations.dart';
import 'package:shikkanime_admin/repositories/anime_repository.dart';
import 'package:shikkanime_admin/repositories/auth_repository.dart';
import 'package:shikkanime_admin/repositories/episode_repository.dart';
import 'package:shikkanime_admin/repositories/tracked_show_repository.dart';
import 'package:shikkanime_admin/router/app_router.dart';
import 'package:shikkanime_admin/viewmodels/auth_view_model.dart';
import 'package:shikkanime_admin/viewmodels/settings_view_model.dart';

/// Starts the administration application.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // Date and time follow the platform locale, whatever the interface language is
  await initializeDateFormatting();

  final settings = SettingsViewModel();
  await settings.load();

  final httpClient = HttpClient(settings);
  final authRepository = AuthRepository(httpClient);
  final authViewModel = AuthViewModel(authRepository);
  httpClient.authProvider = authViewModel;
  await authViewModel.restoreSession();

  final router = createRouter(authViewModel);

  runApp(
    MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: settings),
        ChangeNotifierProvider.value(value: authViewModel),
        Provider.value(value: httpClient),
        Provider.value(value: authRepository),
        Provider(
          create: (context) => AnimeRepository(context.read<HttpClient>()),
        ),
        Provider(
          create: (context) => EpisodeRepository(context.read<HttpClient>()),
        ),
        Provider(
          create: (context) =>
              TrackedShowRepository(context.read<HttpClient>()),
        ),
      ],
      child: AdminApp(router: router),
    ),
  );
}

/// Composition root of the administration interface.
class AdminApp extends StatelessWidget {
  /// Creates the root application widget wired to [router] with an optional widget [key].
  const AdminApp({super.key, required this.router});

  /// Router driving navigation and authentication redirects.
  final GoRouter router;

  @override
  Widget build(BuildContext context) => MaterialApp.router(
    title: 'Shikkanime — Administration',
    theme: AppTheme.light,
    darkTheme: AppTheme.dark,
    localizationsDelegates: const [
      ...GlobalMaterialLocalizations.delegates,
      ...AppLocalizations.localizationsDelegates,
    ],
    supportedLocales: AppLocalizations.supportedLocales,
    routerConfig: router,
    debugShowCheckedModeBanner: false,
  );
}
