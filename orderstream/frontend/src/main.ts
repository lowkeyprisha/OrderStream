import { provideHttpClient } from '@angular/common/http';
import { bootstrapApplication } from '@angular/platform-browser';
import { provideEffects } from '@ngrx/effects';
import { provideState, provideStore } from '@ngrx/store';
import { AppComponent } from './app/app.component';
import { OrderStreamEffects } from './app/store/orderstream.effects';
import { orderStreamFeature } from './app/store/orderstream.reducer';

bootstrapApplication(AppComponent, {
  providers: [
    provideHttpClient(),
    provideStore(),
    provideState(orderStreamFeature),
    provideEffects([OrderStreamEffects])
  ]
}).catch((err) => console.error(err));
