/// Uses the deployed backend by default. run-local.ps1 overrides API_BASE_URL for adb reverse.
class ApiConfig {
  static const baseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'https://smart-backend-bctx.onrender.com',
  );
  static const requestTimeout = Duration(seconds: 12);

  static const String login = '/api/v1/auth/login';

  static const String me = '/api/v1/auth/me';

  static const String myPlots = '/api/v1/me/plots';

  static const String farmingLogs = '/api/v1/me/farming-logs';
}
