import { ComponentFixture, TestBed } from '@angular/core/testing';

import { SlideViewComponent } from './slide-view.component';
import { IconComponent } from '../icon/icon.component';
import { provideZonelessChangeDetection } from '@angular/core';

describe('SlideViewComponent', () => {
  let fixture: ComponentFixture<SlideViewComponent>, component: SlideViewComponent;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection()],
      declarations: [SlideViewComponent, IconComponent]
    }).compileComponents();
    fixture = TestBed.createComponent(SlideViewComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('exposes the open state on the panel for the width transition', async () => {
    const panel = (): HTMLElement => fixture.nativeElement.querySelector('aside.slide-view');

    fixture.componentRef.setInput('open', true);
    await fixture.whenStable();
    expect(panel().getAttribute('data-open')).toBe('true');

    fixture.componentRef.setInput('open', false);
    await fixture.whenStable();
    expect(panel().getAttribute('data-open')).toBe('false');
  });
});
