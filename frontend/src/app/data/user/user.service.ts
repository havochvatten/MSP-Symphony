import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable, switchMap } from 'rxjs';
import { UserInterfaces } from './';
import { environment as env } from '@src/environments/environment';
import { UserSettings } from '@data/user/user.interfaces';

const BASE_URL = env.apiBaseUrl;

@Injectable({
  providedIn: 'root'
})
export default class UserService {
  private readonly http = inject(HttpClient);

  // The server's form login answers with the session cookie only, so the user is fetched afterwards.
  login(username: string, password: string): Observable<UserInterfaces.User> {
    const form = new HttpParams().set('username', username).set('password', password);
    return this.http
      .post(`${BASE_URL}/login`, form, {
        headers: new HttpHeaders({ 'Content-Type': 'application/x-www-form-urlencoded' })
      })
      .pipe(switchMap(() => this.fetchUser()));
  }

  logout() {
    return this.http.post(`${BASE_URL}/logout`, {});
  }

  fetchUser() {
    return this.http.get<UserInterfaces.User>(`${BASE_URL}/getuser`);
  }

  fetchCurrentBaseline() {
    return this.http.get<UserInterfaces.Baseline>(`${BASE_URL}/baselineversion/current`);
  }

  fetchBaseline() {
    return this.http.get<UserInterfaces.Baseline>(
      env.baseline
        ? `${BASE_URL}/baselineversion/name/${env.baseline}`
        : `${BASE_URL}/baselineversion/active`
    );
  }

  fetchBaselines() {
    return this.http.get<UserInterfaces.Baseline[]>(`${BASE_URL}/baselineversion`);
  }

  updateSettings(param: UserSettings) {
    return this.http.put<UserSettings>(`${BASE_URL}/user/settings`, param);
  }
}
