import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { MockStore, provideMockStore } from '@ngrx/store/testing';

import { SharedModule } from '@shared/shared.module';
import { TranslationSetupModule } from '../app-translation-setup.module';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { LoginComponent } from './login.component';
import { UserActions, UserSelectors } from '@data/user';
import { BrandingService } from '@src/app/core/branding/branding.service';
import { TranslateService } from '@ngx-translate/core';
import { provideZonelessChangeDetection } from '@angular/core';

describe('LoginComponent', () => {
  let component: LoginComponent;
  let fixture: ComponentFixture<LoginComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        ReactiveFormsModule,
        SharedModule,
        TranslationSetupModule,
        MatFormFieldModule,
        MatInputModule
      ],
      declarations: [LoginComponent],
      providers: [
        provideMockStore({
          initialState: { user: { baseline: undefined } },
          selectors: [
            { selector: UserSelectors.selectIsInitialLoading, value: false },
            { selector: UserSelectors.selectLoginError, value: undefined }
          ]
        }),
        provideZonelessChangeDetection(),
        {
          provide: BrandingService,
          useValue: {
            configData: {
              showLogos: true,
              loginLogoSrc: 'login-logo.svg',
              loginLogoAlt: { en: 'Our login logo' },
              logoSrc: 'logo.svg',
              logoAlt: { en: 'Our logo' }
            }
          }
        }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(LoginComponent);
    component = fixture.componentInstance;

    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should create loginForm with nonNullable controls as class property', () => {
    expect(component.loginForm).toBeTruthy();
    expect(component.loginForm.get('username')).toBeTruthy();
    expect(component.loginForm.get('password')).toBeTruthy();
    expect(component.loginForm.valid).toBeFalse();
  });

  it('should set loading observable to selectIsInitialLoading', () => {
    expect(component.loading).toBeTruthy();
  });

  it('renders the logo alt texts from the branding config', () => {
    expect(fixture.nativeElement.querySelector('img.duck').getAttribute('alt')).toBe(
      'Our login logo'
    );
    expect(fixture.nativeElement.querySelector('img.logo').getAttribute('alt')).toBe('Our logo');
  });

  it('shows the bottom logo for the current language', () => {
    const translate = TestBed.inject(TranslateService);
    // Preloaded translations make use() switch synchronously instead of fetching the language files
    translate.setTranslation('sv', {});
    translate.setTranslation('fr', {});
    TestBed.inject(BrandingService).configData.logoSrc = { sv: 'logo-sv.svg', en: 'logo-en.svg' };
    const logo = () => fixture.nativeElement.querySelector('img.logo').getAttribute('src');

    translate.use('sv');
    fixture.detectChanges();
    expect(logo()).toBe('logo-sv.svg');

    translate.use('fr');
    fixture.detectChanges();
    expect(logo()).toBe('logo-en.svg');
  });

  describe('submitting the form', () => {
    const submit = async (username: string, password: string) => {
      const dispatch = spyOn(TestBed.inject(MockStore), 'dispatch');
      const type = (field: string, value: string) => {
        const input = fixture.nativeElement.querySelector(`input[formControlName="${field}"]`);
        input.value = value;
        input.dispatchEvent(new Event('input'));
      };
      type('username', username);
      type('password', password);
      await fixture.whenStable();
      fixture.nativeElement.querySelector('button[type="submit"]').click();
      return dispatch;
    };

    it('sends the user name without the spaces around it, and the password as typed', async () => {
      const dispatch = await submit(' anna ', ' secret ');
      expect(dispatch).toHaveBeenCalledOnceWith(
        UserActions.loginUser({ username: 'anna', password: ' secret ' })
      );
    });

    it('does not send a user name of only spaces', async () => {
      const dispatch = await submit('   ', 'secret');
      expect(dispatch).not.toHaveBeenCalled();
    });
  });

  describe('login error', () => {
    const failLogin = async (status: number) => {
      const store = TestBed.inject(MockStore);
      store.overrideSelector(UserSelectors.selectLoginError, { status, message: '' });
      store.refreshState();
      await fixture.whenStable();
    };
    const errorText = () => fixture.nativeElement.querySelector('.error')?.textContent;
    const translated = (key: string) => TestBed.inject(TranslateService).instant(key);

    // The language file arriving after the failed login would render the error by itself
    beforeEach(() => fixture.whenStable());

    it('shows the invalid-credentials text as soon as the login fails with 401', async () => {
      await failLogin(401);
      expect(errorText()).toBe(translated('login.error.invalid-credentials'));
    });

    it('shows the system-unavailable text for any other failed login', async () => {
      await failLogin(503);
      expect(errorText()).toBe(translated('login.error.system-unavailable'));
    });
  });
});
