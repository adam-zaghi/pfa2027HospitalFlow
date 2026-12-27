import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-topbar',
  templateUrl: './topbar.html',
  styleUrl: './topbar.scss',
})
export class TopbarComponent {
  @Input({ required: true }) updatedAt = '';
  @Input() connectionStatus: 'connecting' | 'connected' | 'disconnected' = 'connecting';
}
