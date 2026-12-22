import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, inject } from '@angular/core';
import { DialogRef } from '@shared/dialog/dialog-ref';
import AreaService from '@data/area/area.service';
import { DialogConfig } from '@shared/dialog/dialog-config';
import { UploadedUserDefinedArea } from '@data/area/area.interfaces';
import { Store } from '@ngrx/store';
import { State } from '@src/app/app-reducer';
import { AreaActions } from '@data/area';
import { finalize } from 'rxjs/operators';
import { faExclamationCircle } from '@fortawesome/free-solid-svg-icons';

@Component({
  selector: 'app-upload-user-area-modal',
  templateUrl: './upload-user-area-modal.component.html',
  styleUrls: ['./upload-user-area-modal.component.scss'],
  standalone: false
})
export class UploadUserAreaModalComponent {
  private areaService = inject(AreaService);
  private store = inject<Store<State>>(Store);
  private dialog = inject(DialogRef);
  private config = inject(DialogConfig);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly requiredFileType: string;
  errorIcon = faExclamationCircle;

  // Component state variables
  loading = false;
  uploadedArea?: UploadedUserDefinedArea;
  firstFeatureId?: string;
  inspectionErrorCode?: string;

  constructor() {
    const config = this.config;

    this.requiredFileType = config.data.mimeType;
  }

  onFileSelect(event: Event) {
    this.clearState();
    this.loading = true;
    const files = (event.target as HTMLInputElement).files; //[0];
    // const files = (event.target as HTMLInputElement).files;
    if (files?.length) {
      const file = files[0];
      const formdata = new FormData();
      formdata.append('package', file);
      // TODO: Handle failed inspection

      this.areaService
        .uploadUserArea(formdata)
        .pipe(
          finalize(() => {
            this.loading = false;
            this.cdr.markForCheck();
          })
        )
        .subscribe({
          next: (inspectionResults) => {
            this.uploadedArea = inspectionResults;
            if (inspectionResults.featureIdentifiers.length > 0)
              this.firstFeatureId = inspectionResults.featureIdentifiers[0];
            this.cdr.markForCheck();
          },
          error: (err: HttpErrorResponse) => {
            // TODO: Show in dialog instead of new modal
            // No code when the answer does not come from Symphony, or when the file is over the size limit
            this.inspectionErrorCode = err.error?.errorCode ?? 'OTHER_ERROR';
            this.cdr.markForCheck();
            // this.store.dispatch(AreaActions.inspectUserUploadedAreaFailure({ error: { status, message } }));
          }
        });
    }
  }

  get hasWGS84SRID() {
    return this.uploadedArea && this.uploadedArea.srid !== 4326;
  }

  get packageHasMultipleFeatures() {
    return this.uploadedArea && this.uploadedArea.featureIdentifiers.length > 1;
  }

  confirmImport() {
    this.areaService.confirmUserAreaImport(this.uploadedArea!.key).subscribe({
      next: (importedArea) => this.dialog.close(importedArea),
      error: ({ status, error }) => {
        this.store.dispatch(
          AreaActions.createUserDefinedAreaFailure({ error: { status, message: error } })
        );
        this.dialog.close();
      } // TODO: Show some message?
    });
  }

  cancel = () => {
    this.dialog.close();
  };

  private clearState() {
    this.uploadedArea = this.inspectionErrorCode = this.firstFeatureId = undefined;
  }
}
