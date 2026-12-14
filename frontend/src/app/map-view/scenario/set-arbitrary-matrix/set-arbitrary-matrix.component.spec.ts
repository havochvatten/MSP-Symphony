import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { DialogService } from '@shared/dialog/dialog.service';
import { DialogRef } from '@shared/dialog/dialog-ref';
import { DialogConfig } from '@shared/dialog/dialog-config';
import { SetArbitraryMatrixComponent } from './set-arbitrary-matrix.component';
import { TranslateSpecModule } from '@src/testing/translate-spec.module';
import { provideMockStore } from '@ngrx/store/testing';
import { initialState as area } from '@data/area/area.reducers';
import { MatSelectModule } from '@angular/material/select';
import { provideZonelessChangeDetection } from '@angular/core';
import { FormsModule } from '@angular/forms';

describe('SetArbitraryMatrixComponent', () => {
  let component: SetArbitraryMatrixComponent;
  let fixture: ComponentFixture<SetArbitraryMatrixComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [MatSelectModule, FormsModule, TranslateSpecModule],
      providers: [
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        DialogService,
        DialogRef,
        {
          provide: DialogConfig,
          useValue: {
            data: {
              matrices: [],
              areaName: ''
            }
          }
        },
        provideMockStore({
          initialState: {
            area
          }
        }),
        provideZonelessChangeDetection()
      ],
      declarations: [SetArbitraryMatrixComponent]
    });
    fixture = TestBed.createComponent(SetArbitraryMatrixComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
