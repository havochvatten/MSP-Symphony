import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ApplicationRef, NgModuleRef, provideZonelessChangeDetection } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { provideMockStore } from '@ngrx/store/testing';
import { Subject } from 'rxjs';
import AreaService from '@data/area/area.service';
import { UploadedUserDefinedArea } from '@data/area/area.interfaces';
import { DialogService } from '@shared/dialog/dialog.service';
import { SharedModule } from '@shared/shared.module';
import { TranslateSpecModule } from '@src/testing/translate-spec.module';
import { UploadUserAreaModalComponent } from './upload-user-area-modal.component';

describe('UploadUserAreaModalComponent', () => {
  const textKey = 'map.user-area.upload.';
  let upload: Subject<UploadedUserDefinedArea>;
  let closed: Promise<unknown>;

  const dialog = () => document.body.querySelector('app-upload-user-area-modal')!;
  const spinner = () => dialog().querySelector('mat-spinner');
  const errorNotice = () => dialog().querySelector('.notice.error');
  const button = (key: string) =>
    Array.from(dialog().querySelectorAll('button')).find(
      (b) => b.textContent.trim() === `${textKey}modal.${key}`
    )!;
  const whenStable = () => TestBed.inject(ApplicationRef).whenStable();

  const selectFile = () => {
    const files = new DataTransfer();
    files.items.add(new File(['content'], 'areas.gpkg'));
    const input = dialog().querySelector<HTMLInputElement>('input[type=file]')!;
    input.files = files.files;
    input.dispatchEvent(new Event('change'));
  };

  beforeEach(async () => {
    upload = new Subject();
    TestBed.configureTestingModule({
      imports: [SharedModule, MatButtonModule, MatProgressSpinnerModule, TranslateSpecModule],
      declarations: [UploadUserAreaModalComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideMockStore(),
        { provide: AreaService, useValue: { uploadUserArea: () => upload } }
      ]
    });

    // Opened as in the application: the dialog is a root view of its own, outside any fixture
    closed = TestBed.inject(DialogService).open(
      UploadUserAreaModalComponent,
      TestBed.inject(NgModuleRef),
      { data: { mimeType: 'application/geopackage+sqlite3' } }
    );
    await whenStable();

    selectFile();
    await whenStable();
  });

  afterEach(async () => {
    button('cancel').click();
    await closed;
    expect(document.body.querySelector('app-dialog')).toBeNull();
  });

  it('shows a spinner and keeps confirm disabled while the upload is inspected', () => {
    expect(spinner()).not.toBeNull();
    expect(button('import').disabled).toBeTrue();
  });

  it('shows the inspection result and enables confirm once the upload answers', async () => {
    upload.next({ srid: 3006, featureIdentifiers: ['a', 'b'], key: 'k' });
    upload.complete();
    await whenStable();

    const layers = Array.from(dialog().querySelectorAll('.layer-list li'));
    expect(layers.map((layer) => layer.textContent)).toEqual(['a', 'b']);
    expect(button('import').disabled).toBeFalse();
    expect(spinner()).toBeNull();
  });

  it('shows the inspection error once the upload fails', async () => {
    upload.error(
      new HttpErrorResponse({
        status: 400,
        error: { errorCode: 'NOT_A_GEOPACKAGE', errorMessage: '', requestId: '' }
      })
    );
    await whenStable();

    expect(errorNotice()?.textContent.trim()).toBe(`${textKey}error.NOT_A_GEOPACKAGE`);
    expect(spinner()).toBeNull();
  });

  [
    { answer: 'without a body', error: null },
    { answer: 'with a body that is not from Symphony', error: '<html></html>' }
  ].forEach(({ answer, error }) =>
    it(`shows the general error when the upload fails ${answer}`, async () => {
      upload.error(new HttpErrorResponse({ status: 413, error }));
      await whenStable();

      expect(errorNotice()?.textContent.trim()).toBe(`${textKey}error.OTHER_ERROR`);
      expect(spinner()).toBeNull();
    })
  );

  ['sv', 'en', 'fr'].forEach((lang) =>
    it(`has a text for every inspection error in ${lang}`, async () => {
      const translations = await (await fetch(`assets/i18n/${lang}.json`)).json();

      expect(Object.keys(translations.map['user-area'].upload.error)).toEqual(
        jasmine.arrayWithExactContents([
          'NOT_A_GEOPACKAGE',
          'GEOPACKAGE_NO_FEATURES',
          'GEOPACKAGE_MISSING_GEOMETRY',
          'GEOPACKAGE_OPEN_ERROR',
          'OTHER_ERROR'
        ])
      );
    })
  );
});
