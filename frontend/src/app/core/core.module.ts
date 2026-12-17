import { SharedModule } from '@shared/shared.module';
import { HeaderComponent } from './header/header.component';
import { NgModule, inject } from '@angular/core';
import { FooterComponent } from './footer/footer.component';
import { UserMenuToggleComponent } from './header/user-menu-toggle/user-menu-toggle.component';
import { AboutDialogComponent } from './about/about-dialog.component';
import { MatButtonModule } from '@angular/material/button';

@NgModule({
  declarations: [HeaderComponent, FooterComponent, UserMenuToggleComponent, AboutDialogComponent],
  imports: [SharedModule, MatButtonModule],
  exports: [HeaderComponent, FooterComponent]
})
export class CoreModule {
  constructor() {
    const coreModule = inject(CoreModule, { optional: true, skipSelf: true });

    if (coreModule) {
      throw new Error('The CoreModule should only be imported in the AppModule.');
    }
  }
}
