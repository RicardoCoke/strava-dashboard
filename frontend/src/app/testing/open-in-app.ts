import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { App } from '../app';

/** The whole app with [page] open in it, so a test can switch person. */
export async function openInApp(page: Type<unknown>): Promise<ComponentFixture<App>> {
  const router = TestBed.inject(Router);
  router.resetConfig([{ path: '', component: page }]);
  const fixture = TestBed.createComponent(App);
  await router.navigateByUrl('/');
  fixture.detectChanges();
  return fixture;
}
