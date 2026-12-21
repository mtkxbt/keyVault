import type {SelectOption} from '../components/CustomSelect';

export const AUTO_LOCK_OPTIONS: Array<SelectOption<number>> = [
  {value: 1, label: '1 minute'},
  {value: 5, label: '5 minutes'},
  {value: 15, label: '15 minutes'},
];

export const MAX_ATTEMPTS_OPTIONS: Array<SelectOption<number>> = [
  {value: 3, label: '3 tries'},
  {value: 5, label: '5 tries'},
  {value: 10, label: '10 tries'},
];
