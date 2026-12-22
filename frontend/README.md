# Symphony frontend

## Installation

Install Angular CLI globally `npm install -g @angular/cli`. Run `npm install` to install project dependencies.

## Branding & Customization

The MSP-Symphony frontend is now **100 % generic** by default. All country-, organization-, or Sweden-specific logos, images, and texts have been removed from the main repository.

You can easily switch between a clean/generic version and any branded version (e.g. SwAM/HaV or your own organization) **by modifying configuration only** — no code changes are required.

### 1. Asset folder structure

Create your organization-specific logos inside:
frontend/src/assets/branding/
├── swam/                  # ← original SwAM assets
│   ├── hav-logo-blue.svg
│   ├── Sweden-SwAM-white-horizontal-no-borders.svg
│   ├── hav-logo-black.svg
│   ├── sweden-logotype-english-nomargin.svg
│   └── ...
└── your-org/              # ← create this folder for your own branding
    ├── your-logo-blue.svg
    ├── your-decorative-icon.svg
    ├── your-flag.svg
    └── ...

### 2. Main configuration file

The entire branding is controlled by a single runtime file:

**`frontend/src/assets/config/branding.json`**

The application loads this file automatically on startup.

### 3. All configurable fields

| Field                        | Description                                                                                            | Generic default                  |
|------------------------------|--------------------------------------------------------------------------------------------------------|----------------------------------|
| `flagAlt`                    | Alternative text for the header flag / country logo, per language (see "Alternative texts")            | `undefined`                      |
| `flagSrc`                    | Path to the header flag / country logo, or one path per language (see "Per-language images")           | `undefined`                      |
| `footerTextTranslationKey`   | Translation key for the footer text.                                                                   | `undefined`                      |
| `loginLogoAlt`               | Alternative text for the login page logo, per language (see "Alternative texts")                       | `{ "en": "Long-tailed duck", "sv": "Alfågel", "fr": "Harelde boréale" }`, only with the default `loginLogoSrc` |
| `loginLogoSrc`               | Logo used on the login page (always shown, even when `showLogos` is `false`): a path, or one path per language (see "Per-language images") | `"assets/long-tailed-duck.svg"`  |
| `logoAlt`                    | Alternative text for the logo at the bottom of the login page, per language (see "Alternative texts")  | `{ "en": "Symphony" }`           |
| `logoSrc`                    | Path to the main organization logo, or one path per language (see "Per-language images")               | `undefined`                      |
| `reportCountryLogoAlt`       | Alternative text for the country logo in reports, per language (see "Alternative texts")               | `undefined`                      |
| `reportCountryLogoSrc`       | Path to the country logo used in reports, or one path per language (see "Per-language images")         | `undefined`                      |
| `reportLogoAlt`              | Alternative text for the report logo, per language (see "Alternative texts")                           | `undefined`                      |
| `reportLogoSrc`              | Path to the logo used in reports, or one path per language (see "Per-language images")                 | `undefined`                      |
| `showLogos`                  | Determines whether to show any of the logos listed here (except the login logo, which is always shown) | `false`                          |
| `showReportClosingMatter`    | Determines whether to show the closing paragraph (with link) in reports                                | `false`                          |

#### Alternative texts

Each `*Alt` field is an object with one text per language:

```json
"reportCountryLogoAlt": { "en": "Sweden logo", "sv": "Sveriges logotyp", "fr": "Logo de la Suède" }
```

- Use one key per supported language (`en`, `sv`, `fr`).
- English is used when the selected language is missing.
- `""` marks an image as decorative.
- Plain strings (the old format, e.g. `"logoAlt": "Symphony"`) are no longer accepted. The image gets an empty alt text and an error is logged in the browser console.
- Whenever you set a `*Src`, set the matching `*Alt` too. A custom `loginLogoSrc` without a `loginLogoAlt` gets an empty alt text, not the default duck's.

#### Per-language images

Each `*Src` field is either one path, used in every language, or an object with one path per language:

```json
"flagSrc": {
  "sv": "assets/branding/swam/Sweden-SwAM-white-horizontal-no-borders.svg",
  "en": "assets/branding/swam/Sweden-SwAM-white-horizontal-no-borders-en.svg"
}
```

- The image follows the selected language, also when the user switches language.
- English (the app's default language) is used when the selected language is missing, so the example above shows the English image in French.
- When neither the selected language nor English has a path, no image is shown and an error is logged in the browser console.

### 4. Easy switch between versions

You can switch branding without editing the JSON directly by using the environment configuration.

**In `frontend/src/environments/environment.ts` (or `environment.prod.ts` for released builds):**

```ts
export const environment = {
  // ... other settings
  // Change this single line to switch branding
  brandingFile: 'branding.json'           // ← generic (default)
  // brandingFile: 'branding_swam.json'   // ← SwAM branded
};
```

## Development server

Run `ng serve --ssl` (or `npm start`) for a dev server. It needs a certificate first, see [Local SSL certificate](#local-ssl-certificate). Navigate to [https://localhost:4200/](https://localhost:4200/). The app will automatically reload if you change any of the source files.
 
The dev server forwards API calls and the batch progress WebSocket to a backend. The `PROXY_TARGET` environment variable selects which one, from the list in `proxy.conf.js`:

- `local` is a backend on your own machine, at `http://127.0.0.1:8080`. This is where `mvn quarkus:dev` listens.
- `remote` is the default. Its address in the file is a placeholder, so change it to your own server.

For example, without HTTPS: `PROXY_TARGET=local ng serve --ssl=false`.

### Local SSL certificate

To avoid browser complaints of bad SSL certificate (and make autocomplete work in login form when using devserver) you can generate your own certificate using `npm run generate-cert`. Make sure you also tell your machine to trust it as a root certificate.

## Code scaffolding

Run `ng generate component component-name` to generate a new component. You can also use `ng generate directive|pipe|service|class|guard|interface|enum|module`.

## Build

Run `ng build` to build the project. The build artifacts will be stored in the `dist/` directory. Use the `--configuration="production"` option for a production build.

## Running unit tests

Run `ng test` to execute the unit tests via [Karma](https://karma-runner.github.io).

## Further help

To get more help on the Angular CLI use `ng help` or go check out the [Angular CLI README](https://github.com/angular/angular-cli/blob/master/README.md).

## Attributions

The file `attributions.ts` contains a list of 3rd-party components. The information therein is displayed in the
about-dialog. The list (in particular the version numbers) needs to be kept up to date.

## Good ideas for improvement in frontend:
- Enable strict template checking (strictTemplates = true in tsconfig)
- Migrate from ngx-translate to Angular's standard i18n framework
