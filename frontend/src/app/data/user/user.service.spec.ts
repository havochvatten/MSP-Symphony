import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { environment as env } from '@src/environments/environment';
import UserService from './user.service';
import { User } from './user.interfaces';

describe('UserService', () => {
  let service: UserService;
  let http: HttpTestingController;
  const user: User = { username: 'anna' };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideZonelessChangeDetection()]
    });
    service = TestBed.inject(UserService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('posts the credentials as a form and then fetches the user', () => {
    let result: User | undefined;
    service.login('anna', 'pw').subscribe((u) => (result = u));
    const post = http.expectOne(`${env.apiBaseUrl}/login`);
    expect(post.request.method).toBe('POST');
    expect(post.request.headers.get('Content-Type')).toBe('application/x-www-form-urlencoded');
    expect(post.request.body.toString()).toBe('username=anna&password=pw');
    post.flush(null);
    http.expectOne(`${env.apiBaseUrl}/getuser`).flush(user);
    expect(result).toEqual(user);
  });

  it('posts a password with form-special characters so that a form decoder reads it back', () => {
    const password = 'a+b & c%d å;e=f';
    service.login('anna', password).subscribe();
    const post = http.expectOne(`${env.apiBaseUrl}/login`);
    const decoded = new URLSearchParams(post.request.body.toString());
    expect(decoded.get('username')).toBe('anna');
    expect(decoded.get('password')).toBe(password);
    post.flush(null);
    http.expectOne(`${env.apiBaseUrl}/getuser`).flush(user);
  });
});
