import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { Bell } from '@primeicons/angular/bell';
import { ChartLine } from '@primeicons/angular/chart-line';
import { Clock } from '@primeicons/angular/clock';
import { Cog } from '@primeicons/angular/cog';
import { Database } from '@primeicons/angular/database';
import { ExclamationTriangle } from '@primeicons/angular/exclamation-triangle';

@Component({
  selector: 'app-sidebar',
  imports: [RouterLink, RouterLinkActive, Bell, ChartLine, Clock, Cog, Database, ExclamationTriangle],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.scss',
})
export class SidebarComponent {}
