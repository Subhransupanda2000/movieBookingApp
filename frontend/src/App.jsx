import { useMemo, useState } from 'react';

const movies = [
  { id: 1, title: 'Dune: Part Two', genre: 'Sci-fi', rating: '8.7', year: '2024', duration: '2h 46m', tag: 'NOW SHOWING', image: 'https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg', tone: 'sand' },
  { id: 2, title: 'Inside Out 2', genre: 'Animation', rating: '7.8', year: '2024', duration: '1h 36m', tag: 'FAMILY PICK', image: 'https://image.tmdb.org/t/p/w500/vpnVM9B6NMmQpWeZvzLvDESb2QY.jpg', tone: 'lilac' },
  { id: 3, title: 'Deadpool & Wolverine', genre: 'Action', rating: '8.1', year: '2024', duration: '2h 7m', tag: 'FAN FAVORITE', image: 'https://image.tmdb.org/t/p/w500/8cdWjvZQUExUUTzyp4t6EDMubfO.jpg', tone: 'red' },
  { id: 4, title: 'Oppenheimer', genre: 'Drama', rating: '8.9', year: '2023', duration: '3h', tag: 'OSCAR WINNER', image: 'https://image.tmdb.org/t/p/w500/ptpr0kGAckfQkJeJIt8st5dglvd.jpg', tone: 'blue' },
  { id: 5, title: 'Spider-Man: Across the Spider-Verse', genre: 'Animation', rating: '8.6', year: '2023', duration: '2h 20m', tag: 'CROWD PLEASER', image: 'https://image.tmdb.org/t/p/w500/8Vt6mWEReuy4Of61Lnj5Xj704m8.jpg', tone: 'spider' },
  { id: 6, title: 'The Batman', genre: 'Action', rating: '7.8', year: '2022', duration: '2h 56m', tag: 'BACK BY DEMAND', image: 'https://image.tmdb.org/t/p/w500/74xTEgt7R36Fpooo50r9T25onhq.jpg', tone: 'bat' },
];

const Icon = ({ name, size = 20 }) => {
  const paths = {
    search: <><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></>, heart: <path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8l1.1 1.1L12 21l7.8-7.5 1.1-1.1a5.5 5.5 0 0 0-.1-7.8Z"/>, pin: <><path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></>, ticket: <><path d="M2 9a3 3 0 0 0 0 6v3h20v-3a3 3 0 0 1 0-6V6H2z"/><path d="M13 6v2m0 3v2m0 3v2"/></>, arrow: <><path d="M5 12h14"/><path d="m13 6 6 6-6 6"/></>, close: <><path d="m18 6-12 12M6 6l12 12"/></>, chevron: <path d="m9 18 6-6-6-6"/>, star: <path d="m12 3 2.7 5.5 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.8 1-6.1-4.4-4.3 6.1-.9L12 3Z"/>, play: <path d="m8 5 12 7-12 7V5Z"/>, user: <><circle cx="12" cy="8" r="4"/><path d="M5 21a7 7 0 0 1 14 0"/></>, menu: <><path d="M4 7h16M4 12h16M4 17h16"/></>
  };
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>;
};

function App() {
  const [genre, setGenre] = useState('All films');
  const [query, setQuery] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [favorites, setFavorites] = useState([]);
  const [selectedMovie, setSelectedMovie] = useState(null);
  const [selectedTime, setSelectedTime] = useState('7:30 PM');
  const [selectedDate, setSelectedDate] = useState('Today');
  const [confirmation, setConfirmation] = useState(false);
  const [city, setCity] = useState('New York');
  const [mobileMenu, setMobileMenu] = useState(false);
  const genres = ['All films', 'Action', 'Drama', 'Sci-fi', 'Animation'];
  const filtered = useMemo(() => movies.filter(m => (genre === 'All films' || m.genre === genre) && m.title.toLowerCase().includes(query.toLowerCase())), [genre, query]);
  const toggleFavorite = id => setFavorites(current => current.includes(id) ? current.filter(x => x !== id) : [...current, id]);
  const openBooking = movie => { setSelectedMovie(movie); setConfirmation(false); setSelectedTime('7:30 PM'); };

  return <div className="app-shell">
    <header className="topbar">
      <a className="brand" href="#home" aria-label="Screenhouse home"><span className="brand-mark"><i/><i/><i/></span><span>screen<span className="brand-light">house</span></span></a>
      <nav className={mobileMenu ? 'nav-links nav-open' : 'nav-links'}><a className="nav-active" href="#movies">Movies</a><a href="#experience">The experience</a><a href="#membership">Membership</a></nav>
      <div className="header-actions"><button className="location-button" onClick={() => setCity(city === 'New York' ? 'Brooklyn' : 'New York')}><Icon name="pin" size={17}/><span>{city}</span><span className="tiny-chevron">⌄</span></button><button className="icon-button search-toggle" aria-label="Search movies" onClick={() => setSearchOpen(!searchOpen)}><Icon name="search"/></button><button className="sign-in"><Icon name="user" size={17}/><span>Sign in</span></button><button className="menu-toggle" onClick={() => setMobileMenu(!mobileMenu)} aria-label="Toggle menu"><Icon name="menu"/></button></div>
    </header>

    {searchOpen && <div className="search-bar"><Icon name="search" size={19}/><input autoFocus placeholder="Search movies, genres, or theatres" value={query} onChange={e => {setQuery(e.target.value); document.getElementById('movies')?.scrollIntoView({behavior:'smooth'});}}/><button onClick={() => {setQuery('');setSearchOpen(false)}}><Icon name="close" size={18}/></button></div>}

    <main id="home">
      <section className="hero">
        <div className="hero-image"/>
        <div className="hero-vignette"/>
        <div className="hero-content">
          <div className="eyebrow"><span className="live-dot"/> THE BIG SCREEN, BACK WHERE IT BELONGS</div>
          <h1>Make a night<br/>of <em>something.</em></h1>
          <p>Stories hit different here. Find your next favorite, pick the perfect seat, and let the outside world wait.</p>
          <div className="hero-actions"><a className="button button-primary" href="#movies">Explore movies <Icon name="arrow" size={18}/></a><a className="button button-quiet" href="#experience"><span className="play-icon"><Icon name="play" size={12}/></span> Discover Screenhouse</a></div>
          <div className="hero-note"><div className="avatar-stack"><span>J</span><span>M</span><span>A</span><b>+</b></div><span><strong>4.9/5</strong> from 2,400+ movie lovers</span></div>
        </div>
        <div className="hero-caption"><span className="caption-rule"/> YOUR SEAT IS WAITING <span className="caption-location">01 — 06</span></div>
        <div className="floating-ticket"><div className="ticket-icon"><Icon name="ticket" size={20}/></div><div><strong>Your night, sorted.</strong><span>Great films. Better seats.</span></div><Icon name="arrow" size={18}/></div>
      </section>

      <section className="movie-section section-wrap" id="movies">
        <div className="section-heading"><div><div className="eyebrow section-kicker">CURATED FOR YOUR NEXT NIGHT OUT</div><h2>On the <em>marquee.</em></h2></div><a className="text-link" href="#all-movies">View all movies <Icon name="arrow" size={17}/></a></div>
        <div className="movie-toolbar"><div className="filters" role="tablist" aria-label="Filter movies">{genres.map(g => <button key={g} className={genre === g ? 'filter active-filter' : 'filter'} onClick={() => setGenre(g)}>{g}</button>)}</div><span className="showing-count">SHOWING <b>{filtered.length.toString().padStart(2,'0')}</b> FILMS</span></div>
        <div className="movie-grid">{filtered.map(movie => <article className="movie-card" key={movie.id}>
          <div className={`poster poster-${movie.tone}`}><img src={movie.image} alt={`${movie.title} poster`} loading="lazy"/><div className="poster-shade"/><span className="movie-tag">{movie.tag}</span><button className={`favorite-button ${favorites.includes(movie.id) ? 'is-favorite' : ''}`} onClick={() => toggleFavorite(movie.id)} aria-label={favorites.includes(movie.id) ? 'Remove from favorites' : 'Add to favorites'}><Icon name="heart" size={17}/></button><button className="poster-book" onClick={() => openBooking(movie)}>Book tickets <Icon name="arrow" size={15}/></button></div>
          <div className="movie-info"><div className="movie-title-row"><h3>{movie.title}</h3><span className="rating"><Icon name="star" size={13}/>{movie.rating}</span></div><div className="movie-meta"><span>{movie.genre}</span><i/> <span>{movie.year}</span><i/> <span>{movie.duration}</span></div></div>
        </article>)}</div>
        {filtered.length === 0 && <div className="empty-state">No films found. Try a different search or genre.</div>}
      </section>

      <section className="experience section-wrap" id="experience"><div className="experience-photo"><div className="photo-label"><span className="live-dot"/> THE SCREENHOUSE DIFFERENCE</div><div className="photo-caption">A little more<br/><em>movie magic.</em></div></div><div className="experience-copy"><div className="eyebrow section-kicker">IT'S MORE THAN A MOVIE</div><h2>Come for the film.<br/><em>Stay for the feeling.</em></h2><p>Sink into a seat that feels like yours. Get the good popcorn. Catch every detail on a screen that makes the whole room disappear.</p><div className="perks"><div><b>01</b><span><strong>Room to unwind</strong><small>Oversized recliners, endless legroom.</small></span></div><div><b>02</b><span><strong>Every detail, bigger</strong><small>Laser projection. Immersive sound.</small></span></div><div><b>03</b><span><strong>Good things delivered</strong><small>Snacks and sips, right to your seat.</small></span></div></div><a className="text-link" href="#membership">Meet your new favorite cinema <Icon name="arrow" size={17}/></a></div></section>

      <section className="membership section-wrap" id="membership"><div className="member-content"><span className="member-star">✳</span><div className="eyebrow">THE BEST SEAT IN THE HOUSE IS YOURS</div><h2>Good nights.<br/><em>Even better perks.</em></h2><p>Join House Club for a little more movie in your life. Your first popcorn is on us.</p><a className="button button-primary" href="#join">Join House Club <Icon name="arrow" size={18}/></a></div><div className="member-art"><div className="member-glow"/><div className="club-card"><div className="club-card-top"><span className="brand-mark"><i/><i/><i/></span><span>HOUSE CLUB</span></div><div className="club-card-word">A little<br/><em>extra.</em></div><div className="club-card-bottom"><span>MEMBER SINCE 2024</span><span>✳</span></div></div><span className="orbit orbit-one"/><span className="orbit orbit-two"/></div></section>
    </main>

    <footer className="footer"><a className="brand" href="#home"><span className="brand-mark"><i/><i/><i/></span><span>screen<span className="brand-light">house</span></span></a><span className="footer-tag">A GOOD NIGHT STARTS HERE.</span><div className="footer-links"><a href="#help">Help</a><a href="#terms">Terms</a><a href="#instagram">Instagram ↗</a></div><span className="copyright">© 2024 Screenhouse Cinemas</span></footer>

    {selectedMovie && <div className="modal-backdrop" onMouseDown={e => {if(e.target === e.currentTarget) setSelectedMovie(null)}}><section className="booking-modal" role="dialog" aria-modal="true" aria-labelledby="booking-title"><button className="modal-close" onClick={() => setSelectedMovie(null)} aria-label="Close booking"><Icon name="close"/></button>{confirmation ? <div className="booking-confirmation"><div className="confirm-icon">✓</div><div className="eyebrow">YOU'RE IN</div><h2>It's a date.</h2><p>Your {selectedTime} tickets for <strong>{selectedMovie.title}</strong> are ready to go.</p><button className="button button-primary" onClick={() => setSelectedMovie(null)}>Done <Icon name="arrow" size={18}/></button></div> : <><div className="modal-head"><div className="eyebrow">YOUR NEXT NIGHT OUT</div><h2 id="booking-title">Book <em>tickets.</em></h2><div className="booking-movie"><img src={selectedMovie.image} alt=""/><div><strong>{selectedMovie.title}</strong><span>{selectedMovie.genre} · {selectedMovie.duration} · ★ {selectedMovie.rating}</span></div></div></div><div className="booking-body"><div className="booking-label">PICK A DAY</div><div className="date-options">{['Today','Tomorrow','Sat, Nov 30'].map((day, i) => <button key={day} className={selectedDate === day ? 'date-option selected-option' : 'date-option'} onClick={() => setSelectedDate(day)}><span>{i === 0 ? 'FRI, NOV 29' : i === 1 ? 'SAT, NOV 30' : 'SUN, DEC 01'}</span><strong>{day}</strong></button>)}</div><div className="booking-label cinema-label">NEAR {city.toUpperCase()}</div><div className="cinema-row"><div><strong>Screenhouse Union Square</strong><span>0.8 mi · Premium · Dolby Atmos</span></div><Icon name="chevron" size={18}/></div><div className="booking-label showtime-label">SHOWTIMES <span>All times local</span></div><div className="time-options">{['4:15 PM','7:30 PM','9:45 PM'].map(time => <button key={time} className={selectedTime === time ? 'time-option selected-option' : 'time-option'} onClick={() => setSelectedTime(time)}>{time}<small>Standard</small></button>)}</div></div><div className="modal-footer"><div><span>From</span><strong>$16.50 <small>/ ticket</small></strong></div><button className="button button-primary" onClick={() => setConfirmation(true)}>Choose seats <Icon name="arrow" size={18}/></button></div></>}</section></div>}
  </div>;
}

export default App;
