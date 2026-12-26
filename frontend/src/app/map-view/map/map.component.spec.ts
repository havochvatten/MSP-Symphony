import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MockStore, provideMockStore } from '@ngrx/store/testing';
import { Map as OLMap } from 'ol';
import { config as rxjsConfig } from 'rxjs';

import { MapComponent } from './map.component';
import { MapToolbarComponent } from './map-toolbar/map-toolbar.component';
import { MapOpacitySliderComponent } from './map-opacity-slider/map-opacity-slider.component';
import { CoreModule } from '@src/app/core/core.module';
import {
  ToolbarButtonComponent,
  ToolbarZoomButtonsComponent
} from './toolbar-button/toolbar-button.component';
import { SharedModule } from '@shared/shared.module';
import { TranslationSetupModule } from '@src/app/app-translation-setup.module';
import { initialState as metadata } from '@data/metadata/metadata.reducers';
import { initialState as area } from '@data/area/area.reducers';
import { initialState as scenario } from '@data/scenario/scenario.reducers';
import { initialState as config } from '@data/systemproperties/systemproperties.reducer';
import { initialState as calculation } from '@data/calculation/calculation.reducers';
import { ChangeState, ScenarioLayer } from '@src/app/map-view/map/layers/scenario-layer';
import { ReliabilityLayer } from '@src/app/map-view/map/layers/reliability-layer';
import { MetadataSelectors } from '@data/metadata';
import { BandChange, ReliabilityMap } from '@data/metadata/metadata.interfaces';
import { provideZonelessChangeDetection } from '@angular/core';

describe('MapComponent', () => {
  let fixture: ComponentFixture<MapComponent>, component: MapComponent;

  const initialState = {
    metadata: metadata,
    area: area,
    scenario: scenario,
    calculation: calculation,
    user: { baseline: undefined },
    config: config
  };
  const olMap = () => (component as unknown as { map: OLMap }).map;
  const loadBoundaries = () => {
    const polygon = {
      type: 'Polygon',
      coordinates: [
        [
          [10, 55],
          [11, 55],
          [11, 56],
          [10, 55]
        ]
      ]
    };
    TestBed.inject(MockStore).setState({
      ...initialState,
      area: { ...area, boundaries: [{ name: 'boundary', polygon }] }
    });
  };
  // Lets the promises and the setTimeout in which rxjs reports an unhandled error run first
  const nextMacrotask = () => new Promise((resolve) => setTimeout(resolve));

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [SharedModule, CoreModule, TranslationSetupModule],
      declarations: [
        MapComponent,
        MapToolbarComponent,
        MapOpacitySliderComponent,
        ToolbarZoomButtonsComponent,
        ToolbarButtonComponent
      ],
      providers: [provideMockStore({ initialState }), provideZonelessChangeDetection()]
    }).compileComponents();
    fixture = TestBed.createComponent(MapComponent);
    component = fixture.componentInstance;
    component.mapCenter = [0, 0];
    const mockMenuElement = document.createElement('div');
    Object.defineProperty(component, 'areaOptionsMenu', {
      value: { nativeElement: mockMenuElement },
      writable: true
    });
  });

  it('should create', () => {
    fixture.detectChanges();
    expect(component).toBeTruthy();
  });

  it('disposes the OpenLayers map on destroy', () => {
    fixture.detectChanges();
    const setTargetSpy = spyOn(olMap(), 'setTarget').and.callThrough();
    fixture.destroy(); // triggers ngOnDestroy
    expect(setTargetSpy).toHaveBeenCalledWith(undefined);
  });

  it('leaves the map alone when destroyed while the boundaries load', async () => {
    // Called here and not by change detection, which would drop the promise and with it the error
    const initialized = component.ngAfterViewInit();
    const layers = olMap().getLayers();
    const layerCount = layers.getLength();

    fixture.destroy();
    loadBoundaries();

    await expectAsync(initialized).toBeResolved();
    expect(layers.getLength()).toBe(layerCount);
  });

  describe('reliability layers', () => {
    const reliabilityMap: ReliabilityMap = { ECOSYSTEM: {}, PRESSURE: {} };
    const originalOnUnhandledError = rxjsConfig.onUnhandledError;
    let onUnhandledError: jasmine.Spy;

    const reliabilityLayerCount = () =>
      olMap()
        .getLayers()
        .getArray()
        .filter((layer) => layer instanceof ReliabilityLayer).length;
    const emitReliabilityMap = async (value: ReliabilityMap | null) => {
      const store = TestBed.inject(MockStore);
      store.overrideSelector(MetadataSelectors.selectReliabilityMap, value);
      store.refreshState();
      await nextMacrotask();
    };

    beforeEach(async () => {
      onUnhandledError = jasmine.createSpy('onUnhandledError');
      rxjsConfig.onUnhandledError = onUnhandledError;
      loadBoundaries();
      fixture.detectChanges();
      await nextMacrotask();
      await emitReliabilityMap(reliabilityMap);
    });

    afterEach(() => {
      expect(onUnhandledError).not.toHaveBeenCalled();
      rxjsConfig.onUnhandledError = originalOnUnhandledError;
    });

    it('removes the reliability layers when the reliability map becomes null', async () => {
      expect(reliabilityLayerCount()).toBe(4);

      await emitReliabilityMap(null);
      expect(reliabilityLayerCount()).toBe(0);

      await emitReliabilityMap({ ...reliabilityMap });
      expect(reliabilityLayerCount()).toBe(4);
    });

    it('has nothing to highlight while there is no reliability map', async () => {
      await emitReliabilityMap(null);

      expect(() => component.showReliability('ECOSYSTEM', 1, true)).not.toThrow();
    });
  });

  it('classifyBandChanges should classify correctly', () => {
    expect(ScenarioLayer.classifyBandChanges([{ multiplier: 1.2 } as BandChange])).toBe(
      ChangeState.Red
    );
    expect(ScenarioLayer.classifyBandChanges([{ multiplier: -1.2 } as BandChange])).toBe(
      ChangeState.Green
    );
  });
});
