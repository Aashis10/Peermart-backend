package com.peermart.backend.config;

import com.peermart.backend.entity.Category;
import com.peermart.backend.repository.CategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Safely seeds flat product categories for PeerMart without duplicating or deleting existing records.
 */
@Component
public class CategorySeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CategorySeeder.class);

    private record CategorySeed(String name, String description) {}

    private static final List<CategorySeed> DEFAULT_CATEGORIES = List.of(
            // Preserved core categories
            new CategorySeed("Electronics", "Electronic devices and accessories"),
            new CategorySeed("Books", "Books and educational materials"),

            // Electronics subcategories (flat)
            new CategorySeed("Mobile Phones", "Smartphones, feature phones, and mobile accessories"),
            new CategorySeed("Laptops", "Laptops, ultrabooks, and notebooks"),
            new CategorySeed("Computers and Accessories", "Desktops, monitors, keyboards, mice, and PC parts"),
            new CategorySeed("Tablets", "Tablets, e-readers, and tablet accessories"),
            new CategorySeed("Cameras", "DSLR, mirrorless, action cameras, and lenses"),
            new CategorySeed("Audio Devices", "Headphones, earbuds, speakers, and microphones"),
            new CategorySeed("Gaming Devices", "Consoles, controllers, and gaming gear"),

            // Books and Education
            new CategorySeed("Books and Education", "General books and study resources"),
            new CategorySeed("Academic Books", "School, college, and university textbooks"),
            new CategorySeed("Novels and Fiction", "Fiction, literature, and storybooks"),
            new CategorySeed("Reference Books", "Dictionaries, encyclopedias, and technical manuals"),
            new CategorySeed("Entrance Preparation Books", "IOE, IOM, Loksewa, GRE, SAT, and competitive exam prep"),
            new CategorySeed("Stationery", "Notebooks, calculators, drawing instruments, and study supplies"),

            // Fashion and Clothing
            new CategorySeed("Fashion and Clothing", "Apparel and wearable items"),
            new CategorySeed("Men's Clothing", "Shirts, jackets, pants, and traditional wear for men"),
            new CategorySeed("Women's Clothing", "Dresses, kurtis, jackets, and apparel for women"),
            new CategorySeed("Shoes", "Sneakers, formal shoes, boots, and sandals"),
            new CategorySeed("Bags and Accessories", "Backpacks, handbags, watches, sunglasses, and belts"),

            // Home and Furniture
            new CategorySeed("Home and Furniture", "Household furniture and living essentials"),
            new CategorySeed("Furniture", "Study tables, chairs, beds, bookshelves, and sofas"),
            new CategorySeed("Kitchen Appliances", "Rice cookers, induction stoves, blenders, and kettles"),
            new CategorySeed("Home Appliances", "Heaters, fans, irons, and vacuum cleaners"),
            new CategorySeed("Home Decoration", "Lamps, wall art, rugs, and room decor"),

            // Sports and Fitness
            new CategorySeed("Sports and Fitness", "Sports gear and workout equipment"),
            new CategorySeed("Sports Equipment", "Footballs, cricket gear, badminton rackets, and jerseys"),
            new CategorySeed("Fitness Equipment", "Dumbbells, yoga mats, resistance bands, and pull-up bars"),
            new CategorySeed("Outdoor Equipment", "Camping tents, sleeping bags, trekking poles, and backpacks"),

            // Musical Instruments
            new CategorySeed("Musical Instruments", "Musical instruments and accessories"),
            new CategorySeed("Guitars", "Acoustic, electric, and bass guitars"),
            new CategorySeed("Keyboards", "Digital pianos, MIDI controllers, and synthesizers"),
            new CategorySeed("Other Instruments", "Madal, flute, ukulele, violin, and other instruments"),

            // Vehicles and Accessories
            new CategorySeed("Vehicles and Accessories", "Bicycles, two-wheeler gear, and vehicle accessories"),
            new CategorySeed("Bicycles", "Mountain bikes, road bikes, and city bicycles"),
            new CategorySeed("Vehicle Accessories", "Helmets, riding gloves, locks, and vehicle parts"),

            // Other
            new CategorySeed("Other", "Other second-hand items"),
            new CategorySeed("Miscellaneous Items", "Miscellaneous everyday items")
    );

    private final CategoryRepository categoryRepository;

    public CategorySeeder(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        int addedCount = 0;
        for (CategorySeed seed : DEFAULT_CATEGORIES) {
            if (!categoryRepository.existsByNameIgnoreCase(seed.name())) {
                Category category = new Category();
                category.setName(seed.name());
                category.setDescription(seed.description());
                categoryRepository.save(category);
                addedCount++;
            }
        }
        if (addedCount > 0) {
            log.info("Seeded {} new product categories", addedCount);
        }
    }
}
