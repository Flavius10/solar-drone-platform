import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'ro.axela.platform',
  appName: 'Axela',
  webDir: 'dist/frontend/browser',
  backgroundColor: '#08090a',
  server: {
    // Android serves the app from https://localhost; allow talking to plain-http servers on a LAN while developing.
    androidScheme: 'https',
    cleartext: true,
  },
  ios: {
    contentInset: 'never',
    backgroundColor: '#08090a',
  },
  android: {
    allowMixedContent: true,
    backgroundColor: '#08090a',
  },
  plugins: {
    SplashScreen: { launchShowDuration: 800, backgroundColor: '#08090a', showSpinner: false },
    StatusBar: { style: 'DARK', backgroundColor: '#08090a' },
    PushNotifications: { presentationOptions: ['badge', 'sound', 'alert'] },
  },
};

export default config;
