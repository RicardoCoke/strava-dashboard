import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

/**
 * The hamburger button and slide-over panel that switch between the pages (features 023, 025, 027, 031,
 * 032, 036).
 */
@Component({
  selector: 'app-nav-menu',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './nav-menu.html',
  styleUrl: './nav-menu.scss',
  host: { '(document:keydown.escape)': 'close()' },
})
export class NavMenu {
  private readonly injector = inject(Injector);
  private readonly button = viewChild.required<ElementRef<HTMLButtonElement>>('menuButton');
  private readonly firstLink = viewChild<ElementRef<HTMLAnchorElement>>('firstLink');

  protected readonly open = signal(false);

  /** In menu order; `gap` starts a new group. Icons are 24×24 stroke paths. */
  protected readonly links = [
    { path: '/', label: 'Performance', gap: false, icon: 'M3 12h4l3-8 4 16 3-8h4' },
    {
      path: '/recovery',
      label: 'Recovery',
      gap: false,
      icon: 'M12 20s-7-4.35-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.65-7 10-7 10z',
    },
    {
      path: '/calendar',
      label: 'Calendar',
      gap: false,
      icon: 'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM3 10h18M8 3v4M16 3v4',
    },
    {
      path: '/compare',
      label: 'Compare',
      gap: true,
      icon: 'M7 4 3 8l4 4M3 8h14M17 12l4 4-4 4M21 16H7',
    },
    {
      path: '/plan-builder',
      label: 'Plan builder',
      gap: true,
      icon: 'M10 6h10M10 12h10M10 18h10M4 6l1 1 2-2M4 12l1 1 2-2M4 18l1 1 2-2',
    },
    {
      path: '/weight',
      label: 'Weight',
      gap: true,
      icon: 'M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4zM8 11a4 4 0 0 1 8 0M12 11l1.5-2.5',
    },
    { path: '/gym', label: 'Gym', gap: true, icon: 'M6 8v8M18 8v8M3 10v4M21 10v4M6 12h12' },
  ];

  protected show(): void {
    this.open.set(true);
    afterNextRender(() => this.firstLink()?.nativeElement.focus(), { injector: this.injector });
  }

  /** Keeps Tab inside the modal panel: wraps from its last control to its first and back. */
  protected trapTab(event: Event): void {
    const panel = event.currentTarget as HTMLElement;
    const controls = Array.from(panel.querySelectorAll<HTMLElement>('button, a[href]'));
    const first = controls[0];
    const last = controls[controls.length - 1];
    const shift = (event as KeyboardEvent).shiftKey;
    if (!shift && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    } else if (shift && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    }
  }

  protected close(): void {
    if (!this.open()) {
      return;
    }
    this.open.set(false);
    this.button().nativeElement.focus();
  }
}
