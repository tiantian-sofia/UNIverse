import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Polls } from './polls';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';

describe('Polls', () => {
  let component: Polls;
  let fixture: ComponentFixture<Polls>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Polls],
      providers: [provideHttpClient(), provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(Polls);
    component = fixture.componentInstance;
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should initialize with default values', () => {
    expect(component.polls).toEqual([]);
    expect(component.filterText).toBe('');
    expect(component.activeTab).toBe('all');
    expect(component.isLoading).toBe(true);
    expect(component.votingPollId).toBeNull();
  });

  it('should filter polls by active tab', () => {
    component.polls = [
      { pollId: '1', pollQuestion: 'Q1', options: [], status: 'ACTIVE', totalVotes: 0, endDate: '' },
      { pollId: '2', pollQuestion: 'Q2', options: [], status: 'CLOSED', totalVotes: 0, endDate: '' },
    ];
    component.activeTab = 'active';
    const result = component.filteredPolls();
    expect(result.length).toBe(1);
    expect(result[0].status).toBe('ACTIVE');
  });

  it('should filter polls by search text', () => {
    component.polls = [
      { pollId: '1', pollQuestion: 'Office hours', options: [], status: 'ACTIVE', totalVotes: 0, endDate: '' },
      { pollId: '2', pollQuestion: 'Study format', options: [], status: 'ACTIVE', totalVotes: 0, endDate: '' },
    ];
    component.filterText = 'office';
    component.activeTab = 'all';
    const result = component.filteredPolls();
    expect(result.length).toBe(1);
    expect(result[0].pollQuestion).toBe('Office hours');
  });

  it('should show all polls when no filter', () => {
    component.polls = [
      { pollId: '1', pollQuestion: 'Q1', options: [], status: 'ACTIVE', totalVotes: 0, endDate: '' },
      { pollId: '2', pollQuestion: 'Q2', options: [], status: 'CLOSED', totalVotes: 0, endDate: '' },
    ];
    component.activeTab = 'all';
    component.filterText = '';
    const result = component.filteredPolls();
    expect(result.length).toBe(2);
  });
});
