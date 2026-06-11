export interface PollOption {
  optionText: string;
  voteCount: number;
  votePercentage: number;
}

export interface Poll {
  pollId: string;
  pollQuestion: string;
  options: PollOption[];
  status: string;
  totalVotes: number;
  endDate: string;
}

export interface CreatePollRequest {
  pollQuestion: string;
  options: string[];
  endDate: string;
  visibility?: string;
}

export interface VotePollRequest {
  pollId: string;
  voterId: string;
  selectedOptionIndex: number;
}
