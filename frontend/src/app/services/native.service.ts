import { Injectable, NgZone } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { API_BASE, isNativeApp } from '../config/api.config';

const PUSH_TOKEN_KEY = 'axela-push-token';

/**
 * Everything that only exists in the installed phone app (camera, push, status bar, network).
 * In a normal browser every method is a harmless no-op, so pages can call it unconditionally.
 */
@Injectable({ providedIn: 'root' })
export class NativeService {
  readonly isNative = isNativeApp();

  private onlineSubject = new BehaviorSubject<boolean>(typeof navigator === 'undefined' ? true : navigator.onLine);
  online$ = this.onlineSubject.asObservable();

  private pushStarted = false;

  constructor(private http: HttpClient, private router: Router, private zone: NgZone) {
    window.addEventListener('online', () => this.setOnline(true));
    window.addEventListener('offline', () => this.setOnline(false));
    if (this.isNative) {
      void this.initNativeShell();
    }
  }

  get online(): boolean {
    return this.onlineSubject.value;
  }

  private setOnline(value: boolean): void {
    this.zone.run(() => this.onlineSubject.next(value));
  }

  private async initNativeShell(): Promise<void> {
    try {
      const { Network } = await import('@capacitor/network');
      const status = await Network.getStatus();
      this.setOnline(status.connected);
      await Network.addListener('networkStatusChange', s => this.setOnline(s.connected));
    } catch { /* plugin missing */ }
    try {
      const { StatusBar, Style } = await import('@capacitor/status-bar');
      await StatusBar.setStyle({ style: Style.Dark });
      await StatusBar.setOverlaysWebView({ overlay: true });
    } catch { /* not supported on this platform */ }
    try {
      const { SplashScreen } = await import('@capacitor/splash-screen');
      await SplashScreen.hide();
    } catch { /* ignore */ }
    try {
      const { App } = await import('@capacitor/app');
      await App.addListener('backButton', ({ canGoBack }) => {
        if (canGoBack) {
          window.history.back();
        } else {
          void App.exitApp();
        }
      });
    } catch { /* ignore */ }
  }

  /** Opens the camera (or photo picker) and returns a JPEG file, or null if cancelled / not on a phone. */
  async takePhoto(): Promise<File | null> {
    if (!this.isNative) return null;
    try {
      const { Camera, CameraResultType, CameraSource } = await import('@capacitor/camera');
      const photo = await Camera.getPhoto({
        quality: 85,
        resultType: CameraResultType.Uri,
        source: CameraSource.Prompt,
        correctOrientation: true,
      });
      if (!photo.webPath) return null;
      const blob = await (await fetch(photo.webPath)).blob();
      return new File([blob], `photo_${Date.now()}.${photo.format || 'jpg'}`, { type: blob.type || 'image/jpeg' });
    } catch {
      return null; // user cancelled or permission denied
    }
  }

  /** Asks for permission and sends this phone's push token to the server. Call after login. */
  async startPush(): Promise<void> {
    if (!this.isNative || this.pushStarted) return;
    this.pushStarted = true;
    try {
      const { PushNotifications } = await import('@capacitor/push-notifications');
      const perm = await PushNotifications.requestPermissions();
      if (perm.receive !== 'granted') return;

      await PushNotifications.addListener('registration', t => {
        localStorage.setItem(PUSH_TOKEN_KEY, t.value);
        const platform = (globalThis as any).Capacitor?.getPlatform?.() === 'ios' ? 'IOS' : 'ANDROID';
        this.http.post(`${API_BASE}/api/devices`, { token: t.value, platform }).subscribe({ error: () => {} });
      });
      await PushNotifications.addListener('registrationError', () => {});
      await PushNotifications.addListener('pushNotificationActionPerformed', action => {
        const route = action.notification?.data?.route;
        if (typeof route === 'string' && route.startsWith('/')) {
          this.zone.run(() => void this.router.navigateByUrl(route));
        }
      });
      await PushNotifications.register();
    } catch {
      this.pushStarted = false;
    }
  }

  /** Forget this phone on the server (call before logout clears the session). */
  stopPush(): void {
    const token = localStorage.getItem(PUSH_TOKEN_KEY);
    if (!token) return;
    localStorage.removeItem(PUSH_TOKEN_KEY);
    this.http.delete(`${API_BASE}/api/devices`, { params: { token } }).subscribe({ error: () => {} });
  }
}
